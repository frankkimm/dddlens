package de.kimmlingen.dddlens.spi.catalog;

import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An entry of a software catalogue as an extension reads it.
 *
 * @param kind        kind of entry
 * @param name        name
 * @param title       title or {@code null}
 * @param description description or {@code null}
 * @param owner       who is responsible, or {@code null}
 * @param system      product system it belongs to, or {@code null}
 * @param area        business area it belongs to, or {@code null}
 * @param type        type, or {@code null}
 * @param lifecycle   lifecycle, or {@code null}
 * @param links       links by title, in the order of the file
 * @param assignment  how the entry is found in the deliveries
 * @param provides    names of the interfaces it provides
 * @param consumes    names of the interfaces it consumes
 * @param targets     files a reference entry points to
 * @param line        line of the file where the entry starts, from 1; 0 if unknown
 * @param definition  the definition of an interface entry, or {@code null}
 */
public record CatalogFact(CatalogEntry.Kind kind, String name, String title, String description, String owner,
        String system, String area, String type, String lifecycle, Map<String, String> links,
        CatalogEntry.Assignment assignment, List<String> provides, List<String> consumes, List<String> targets,
        int line, CatalogEntry.Definition definition) {

    /**
     * Creates an entry without definition.
     *
     * @param kind        kind of entry
     * @param name        name
     * @param title       title or {@code null}
     * @param description description or {@code null}
     * @param owner       owner or {@code null}
     * @param system      system or {@code null}
     * @param area        area or {@code null}
     * @param type        type or {@code null}
     * @param lifecycle   lifecycle or {@code null}
     * @param links       links or {@code null}
     * @param assignment  assignment or {@code null}
     * @param provides    provided interfaces or {@code null}
     * @param consumes    consumed interfaces or {@code null}
     * @param targets     targets or {@code null}
     * @param line        line, from 1; 0 if unknown
     */
    public CatalogFact(final CatalogEntry.Kind kind, final String name, final String title,
            final String description, final String owner, final String system, final String area,
            final String type, final String lifecycle, final Map<String, String> links,
            final CatalogEntry.Assignment assignment, final List<String> provides, final List<String> consumes,
            final List<String> targets, final int line) {
        this(kind, name, title, description, owner, system, area, type, lifecycle, links, assignment, provides,
            consumes, targets, line, null);
    }

    /**
     * Validates and copies.
     *
     * @param kind        not {@code null}
     * @param name        not blank
     * @param title       title or {@code null}
     * @param description description or {@code null}
     * @param owner       owner or {@code null}
     * @param system      system or {@code null}
     * @param area        area or {@code null}
     * @param type        type or {@code null}
     * @param lifecycle   lifecycle or {@code null}
     * @param links       {@code null} becomes empty
     * @param assignment  {@code null} becomes none
     * @param provides    {@code null} becomes empty
     * @param consumes    {@code null} becomes empty
     * @param targets     {@code null} becomes empty
     * @param line        negative becomes 0
     */
    public CatalogFact {
        Objects.requireNonNull(kind, "kind");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a catalogue entry needs a name");
        }
        links = links == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(links));
        assignment = assignment == null ? CatalogEntry.Assignment.NONE : assignment;
        provides = provides == null ? List.of() : List.copyOf(provides);
        consumes = consumes == null ? List.of() : List.copyOf(consumes);
        targets = targets == null ? List.of() : List.copyOf(targets);
        line = Math.max(0, line);
    }

    /**
     * Creates a fact whose line is not known.
     *
     * @param kind        kind of entry
     * @param name        name
     * @param title       title or {@code null}
     * @param description description or {@code null}
     * @param owner       owner or {@code null}
     * @param system      system or {@code null}
     * @param area        area or {@code null}
     * @param type        type or {@code null}
     * @param lifecycle   lifecycle or {@code null}
     * @param links       links or {@code null}
     * @param assignment  assignment or {@code null}
     * @param provides    provided interfaces or {@code null}
     * @param consumes    consumed interfaces or {@code null}
     * @param targets     targets or {@code null}
     */
    public CatalogFact(final CatalogEntry.Kind kind, final String name, final String title,
            final String description, final String owner, final String system, final String area,
            final String type, final String lifecycle, final Map<String, String> links,
            final CatalogEntry.Assignment assignment, final List<String> provides, final List<String> consumes,
            final List<String> targets) {
        this(kind, name, title, description, owner, system, area, type, lifecycle, links, assignment, provides,
            consumes, targets, 0);
    }

    /**
     * The entry in the terms of the domain.
     *
     * @param file the file it is written in
     * @return the entry
     */
    public CatalogEntry entry(final String file) {
        return new CatalogEntry(kind, name, title, description, owner, system, area, type, lifecycle, links,
            assignment, provides, consumes, targets, file, line, definition);
    }
}
