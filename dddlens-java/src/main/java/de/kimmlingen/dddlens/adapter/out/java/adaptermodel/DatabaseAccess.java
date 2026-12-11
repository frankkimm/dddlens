package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Recognises how an application accesses its database: every own type is put to the technologies of the run, which
 * tell the kind of access they see in it (persistence types, repositories, mappers). A few types of each kind are
 * kept as evidence.
 */
final class DatabaseAccess {

    /** Most evidence kept per kind of access. */
    private static final int EVIDENCE = 3;

    private final CodeTypes code;
    private final JavaTechnologies technologies;

    /**
     * Creates the reader.
     *
     * @param code         own types and class path
     * @param technologies the Java technologies of the run
     */
    DatabaseAccess(final CodeTypes code, final JavaTechnologies technologies) {
        this.code = code;
        this.technologies = technologies;
    }

    /**
     * Reads the access of the application.
     *
     * @return the access; empty if the application accesses no database
     */
    Optional<DatabaseUse> read() {
        final Map<Access, Set<TypeRef>> found = new TreeMap<>();
        for (final TypeDescription type : code.types().values()) {
            technologies.databaseAccess(type).ifPresent(access -> found.computeIfAbsent(access, key -> new TreeSet<>())
                .add(TypeRef.of(type.getName())));
        }
        if (found.isEmpty()) {
            return Optional.empty();
        }
        final List<TypeRef> evidence = new ArrayList<>();
        found.values().forEach(types -> types.stream().limit(EVIDENCE).forEach(evidence::add));
        return Optional.of(new DatabaseUse(new TreeSet<>(found.keySet()), evidence));
    }
}
