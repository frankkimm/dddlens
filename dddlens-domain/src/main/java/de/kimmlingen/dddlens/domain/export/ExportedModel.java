package de.kimmlingen.dddlens.domain.export;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Content of a model export as read back: the state of the architecture of one application as dddlens wrote it.
 * Unlike the architecture model it holds only what the export contains, so that exports of earlier dddlens versions
 * and exports kept in version control can be read and compared without running dddlens again.
 *
 * @param label            name of the state for messages and reports, e.g. a file or a commit
 * @param formatVersion    version of the export format
 * @param generatorVersion version of dddlens that wrote the export; {@code null} if the export does not name it
 * @param language         language of the finding messages
 * @param application      analysed application
 * @param types            types in scope, sorted by name
 * @param relations        relations between types, sorted
 * @param findings         findings of the run, sorted
 * @param edges            edges of the application; {@code null} if the export has no such section
 * @param views            parts, use cases and modules; empty sections if the export has none
 */
public record ExportedModel(String label, int formatVersion, String generatorVersion, String language,
        ExportedApplication application, List<ExportedType> types, List<ExportedRelation> relations,
        List<ExportedFinding> findings, ExportedEdges edges, ExportedViews views) {

    /**
     * Creates an export without parts, use cases and modules.
     *
     * @param label            not blank
     * @param formatVersion    at least {@code 1}
     * @param generatorVersion version or {@code null}
     * @param language         language or {@code null}
     * @param application      not {@code null}
     * @param types            types or {@code null}
     * @param relations        relations or {@code null}
     * @param findings         findings or {@code null}
     * @param edges            edges or {@code null}
     */
    public ExportedModel(final String label, final int formatVersion, final String generatorVersion,
            final String language, final ExportedApplication application, final List<ExportedType> types,
            final List<ExportedRelation> relations, final List<ExportedFinding> findings, final ExportedEdges edges) {
        this(label, formatVersion, generatorVersion, language, application, types, relations, findings, edges, null);
    }

    /**
     * Validates and normalises the components.
     *
     * @param label            not blank
     * @param formatVersion    at least {@code 1}
     * @param generatorVersion version or {@code null}; blank becomes {@code null}
     * @param language         language; {@code null} becomes {@code en}
     * @param application      not {@code null}
     * @param types            types; {@code null} becomes empty; sorted by name, names unique
     * @param relations        relations; {@code null} becomes empty; sorted
     * @param findings         findings; {@code null} becomes empty; sorted
     * @param edges            edges or {@code null}
     * @param views            sections or {@code null}; {@code null} becomes {@link ExportedViews#EMPTY}
     */
    public ExportedModel {
        views = views == null ? ExportedViews.EMPTY : views;
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        if (formatVersion < 1) {
            throw new IllegalArgumentException("formatVersion must be at least 1: " + formatVersion);
        }
        generatorVersion = generatorVersion == null || generatorVersion.isBlank() ? null : generatorVersion;
        language = language == null || language.isBlank() ? "en" : language;
        Objects.requireNonNull(application, "application");
        types = types == null ? List.of()
            : types.stream().sorted(Comparator.comparing(ExportedType::name)).toList();
        for (int index = 1; index < types.size(); index++) {
            if (types.get(index).name().equals(types.get(index - 1).name())) {
                throw new IllegalArgumentException("type listed twice: " + types.get(index).name());
            }
        }
        relations = relations == null ? List.of() : relations.stream().sorted().toList();
        findings = findings == null ? List.of() : findings.stream().sorted().toList();
    }

    /**
     * Returns a type by its qualified name.
     *
     * @param name qualified name
     * @return the type, empty if the export does not contain it
     */
    public Optional<ExportedType> type(final String name) {
        return types.stream().filter(type -> type.name().equals(name)).findFirst();
    }

    /**
     * Tells whether the export has the section with the edges of the application. An export written by a dddlens
     * version that names itself leaves the section out only when the application has no edges; an older export
     * without the section does not tell.
     *
     * @return {@code true} if the edges are known, possibly empty
     */
    public boolean edgesKnown() {
        return edges != null || generatorVersion != null;
    }

    /**
     * Returns the edges, empty if the section is missing.
     *
     * @return the edges
     */
    public ExportedEdges edgesOrEmpty() {
        return edges == null ? ExportedEdges.EMPTY : edges;
    }

    /**
     * Tells whether layer and module of the types are known. Exports written before dddlens recorded them have
     * neither a placement on any type nor a generator version.
     *
     * @return {@code true} if the placement is known, possibly empty
     */
    public boolean placementKnown() {
        return generatorVersion != null || types.stream().anyMatch(ExportedType::hasPlacement);
    }
}
