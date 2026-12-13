package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Assignment;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Creation;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Read;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.CallSites.Site;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Calls of the classes, fields their constructors set from parameters and values of {@code static final} string
 * fields, read from the class files without loading them and kept per class, so that each class file is read once.
 */
final class CallSiteCache {

    private static final Read NOTHING = new Read(List.of(), Map.of(), List.of(), List.of());

    private final CodeTypes code;
    private final Map<String, Map<String, String>> constants = new HashMap<>();
    private final Map<String, Read> reads = new HashMap<>();
    private Set<String> factories = Set.of();

    /**
     * Creates the cache.
     *
     * @param code own types and class path
     */
    CallSiteCache(final CodeTypes code) {
        this.code = code;
    }

    /**
     * Sets the calls whose result carries the value of their first argument; set before the first class is read.
     *
     * @param factories calls as {@code internalOwner#method}
     */
    void factories(final Set<String> factories) {
        this.factories = Set.copyOf(factories);
    }

    /**
     * Returns the calls of a class.
     *
     * @param className binary name of the class
     * @return the calls; empty if the class file cannot be found
     */
    List<Site> sites(final String className) {
        return read(className).sites();
    }

    /**
     * Returns the calls of factories of a class.
     *
     * @param className binary name of the class
     * @return the calls; empty if the class file cannot be found
     */
    List<Creation> creations(final String className) {
        return read(className).creations();
    }

    /**
     * Returns the values the methods without parameters of a class return.
     *
     * @param className binary name of the class
     * @return the values; empty if the class file cannot be found
     */
    List<CallSites.Return> returns(final String className) {
        return read(className).returns();
    }

    /**
     * Tells which constructor parameter sets a field of a class.
     *
     * @param className binary name of the class
     * @param field     name of the field
     * @return the constructor and the index of its parameter; empty if no constructor sets the field from one
     */
    Optional<Assignment> assignment(final String className, final String field) {
        return Optional.ofNullable(read(className).assignments().get(field));
    }

    private Read read(final String className) {
        return reads.computeIfAbsent(className, name -> code.classFile(name)
            .map(bytes -> CallSites.read(bytes, this::constant, factories)).orElse(NOTHING));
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
