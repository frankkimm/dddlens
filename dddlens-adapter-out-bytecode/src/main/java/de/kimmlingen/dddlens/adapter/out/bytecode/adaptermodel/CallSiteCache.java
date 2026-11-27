package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.CallSites.Site;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Calls of the classes and values of {@code static final} string fields, read from the class files without loading
 * them and kept per class, so that each class file is read once.
 */
final class CallSiteCache {

    private final CodeTypes code;
    private final Map<String, Map<String, String>> constants = new HashMap<>();
    private final Map<String, List<Site>> sites = new HashMap<>();

    /**
     * Creates the cache.
     *
     * @param code own types and class path
     */
    CallSiteCache(final CodeTypes code) {
        this.code = code;
    }

    /**
     * Returns the calls of a class.
     *
     * @param className binary name of the class
     * @return the calls; empty if the class file cannot be found
     */
    List<Site> sites(final String className) {
        return sites.computeIfAbsent(className, name -> code.classFile(name)
            .map(bytes -> CallSites.read(bytes, this::constant)).orElse(List.of()));
    }

    /**
     * Finds the value of a field.
     *
     * @param field field as {@code owner.name}, the owner as internal name
     * @return the value, if the field is a string constant
     */
    Optional<String> constant(final String field) {
        final int dot = field.lastIndexOf('.');
        if (dot < 0) {
            return Optional.empty();
        }
        final String owner = field.substring(0, dot).replace('/', '.');
        final Map<String, String> values = constants.computeIfAbsent(owner, name -> code.classFile(name)
            .map(CallSites::constants).orElse(Map.of()));
        return Optional.ofNullable(values.get(field.substring(dot + 1)));
    }
}
