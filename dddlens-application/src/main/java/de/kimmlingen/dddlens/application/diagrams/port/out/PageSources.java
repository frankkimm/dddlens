package de.kimmlingen.dddlens.application.diagrams.port.out;

import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.source.SourceRef;
import java.nio.file.Path;
import java.util.Map;

/**
 * Where the links of a page into the sources lead: the repository, commit and folder of the documented project for
 * the places that bring none of their own, and the files found for types.
 *
 * @param repository address of the project's repository; {@code null} if unknown
 * @param commit     the analysed commit; {@code null} if unknown
 * @param copy       the project folder; {@code null} if unknown
 * @param types      the file of each type a page links to, absolute, by qualified name
 * @param copies     the copies of other repositories fetched by the run, e.g. of the deliveries
 */
public record PageSources(String repository, String commit, Path copy, Map<String, Path> types,
        SourceCopies copies) {

    /** Nothing known: links into the sources stay plain text, except places that bring their own repository. */
    public static final PageSources NONE = new PageSources(null, null, null, null, null);

    /**
     * Copies the files of the types.
     *
     * @param repository repository or {@code null}
     * @param commit     commit or {@code null}
     * @param copy       folder or {@code null}
     * @param types      files or {@code null}
     * @param copies     copies or {@code null}
     */
    public PageSources {
        types = types == null ? Map.of() : Map.copyOf(types);
        copies = copies == null ? SourceCopies.NONE : copies;
    }

    /**
     * Creates the sources of the project without copies of other repositories.
     *
     * @param repository repository or {@code null}
     * @param commit     commit or {@code null}
     * @param copy       folder or {@code null}
     * @param types      files or {@code null}
     */
    public PageSources(final String repository, final String commit, final Path copy,
            final Map<String, Path> types) {
        this(repository, commit, copy, types, null);
    }

    /**
     * Resolves a link that carries a place in the sources.
     *
     * @param link the link of a cell, starting with {@link SourceRef#PREFIX}
     * @return the target; {@code null} if the link carries no place or the place cannot be reached
     */
    public String target(final String link) {
        return SourceRef.parse(link).map(copies::located).map(place -> place.within(repository, commit, copy))
            .map(place -> {
                if (place.kind() != SourceRef.Kind.TYPE) {
                    return place;
                }
                final Path file = types.get(outermost(place.path()));
                return file == null ? null : place.inFile(file);
            }).flatMap(SourceRef::target).orElse(null);
    }

    /**
     * The outermost type of a qualified name, whose file holds the nested types.
     *
     * @param qualifiedName qualified name, nested types after {@code $}
     * @return the name of the outermost type
     */
    public static String outermost(final String qualifiedName) {
        final int nested = qualifiedName.indexOf('$');
        return nested < 0 ? qualifiedName : qualifiedName.substring(0, nested);
    }
}
