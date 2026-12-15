package de.kimmlingen.dddlens.domain.catalog;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An entry of a software catalogue: a component, a product system, a business area, an interface or a reference to
 * further files.
 *
 * @param kind        kind of entry
 * @param name        name, unique per kind
 * @param title       title; empty if none
 * @param description description; empty if none
 * @param owner       who is responsible; empty if not named
 * @param system      the product system it belongs to; empty if none
 * @param area        the business area it belongs to; empty if none
 * @param type        type, e.g. {@code service} or {@code openapi}; empty if none
 * @param lifecycle   lifecycle, e.g. {@code production}; empty if none
 * @param links       links by title, in the order of the file
 * @param assignment  how the entry is found in the deliveries
 * @param provides    names of the interfaces it provides
 * @param consumes    names of the interfaces it consumes
 * @param targets     files a reference entry points to
 * @param file        file the entry is written in
 * @param line        line of the file where the entry starts, from 1; 0 if unknown
 * @param definition  the definition of an interface entry, e.g. the file of its specification; {@code null} if none
 */
public record CatalogEntry(Kind kind, String name, String title, String description, String owner, String system,
        String area, String type, String lifecycle, Map<String, String> links, Assignment assignment,
        List<String> provides, List<String> consumes, List<String> targets, String file, int line,
        Definition definition) {

    /**
     * Validates and copies.
     *
     * @param kind        not {@code null}
     * @param name        not blank
     * @param title       {@code null} becomes empty
     * @param description {@code null} becomes empty
     * @param owner       {@code null} becomes empty
     * @param system      {@code null} becomes empty
     * @param area        {@code null} becomes empty
     * @param type        {@code null} becomes empty
     * @param lifecycle   {@code null} becomes empty
     * @param links       {@code null} becomes empty
     * @param assignment  {@code null} becomes none
     * @param provides    {@code null} becomes empty
     * @param consumes    {@code null} becomes empty
     * @param targets     {@code null} becomes empty
     * @param file        {@code null} becomes empty
     * @param line        negative becomes 0
     * @param definition  definition or {@code null}
     */
    public CatalogEntry {
        Objects.requireNonNull(kind, "kind");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a catalogue entry needs a name");
        }
        title = text(title);
        description = text(description);
        owner = text(owner);
        system = text(system);
        area = text(area);
        type = text(type);
        lifecycle = text(lifecycle);
        links = links == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(links));
        assignment = assignment == null ? Assignment.NONE : assignment;
        provides = provides == null ? List.of() : List.copyOf(provides);
        consumes = consumes == null ? List.of() : List.copyOf(consumes);
        targets = targets == null ? List.of() : List.copyOf(targets);
        file = text(file);
        line = Math.max(0, line);
    }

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
     * @param file        file or {@code null}
     * @param line        line, from 1; 0 if unknown
     */
    public CatalogEntry(final Kind kind, final String name, final String title, final String description,
            final String owner, final String system, final String area, final String type, final String lifecycle,
            final Map<String, String> links, final Assignment assignment, final List<String> provides,
            final List<String> consumes, final List<String> targets, final String file, final int line) {
        this(kind, name, title, description, owner, system, area, type, lifecycle, links, assignment, provides,
            consumes, targets, file, line, null);
    }

    /**
     * Creates an entry whose line is not known.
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
     * @param file        file or {@code null}
     */
    public CatalogEntry(final Kind kind, final String name, final String title, final String description,
            final String owner, final String system, final String area, final String type, final String lifecycle,
            final Map<String, String> links, final Assignment assignment, final List<String> provides,
            final List<String> consumes, final List<String> targets, final String file) {
        this(kind, name, title, description, owner, system, area, type, lifecycle, links, assignment, provides,
            consumes, targets, file, 0);
    }

    private static String text(final String value) {
        return value == null ? "" : value;
    }

    /**
     * The file with the line where the entry starts, e.g. {@code catalog-info.yaml:12}.
     *
     * @return the file, with the line if known
     */
    public String place() {
        return line > 0 && !file.isEmpty() ? file + ":" + line : file;
    }

    /**
     * Title, else name.
     *
     * @return the text to show
     */
    public String shown() {
        return title.isBlank() ? name : title;
    }

    /** Kinds of entries. */
    public enum Kind {

        /** A component, e.g. a service. */
        COMPONENT,

        /** A product system that groups components. */
        PRODUCT_SYSTEM,

        /** A business area that groups product systems. */
        BUSINESS_AREA,

        /** An interface. */
        API,

        /** A reference to further files of the catalogue. */
        LOCATION
    }

    /**
     * How a component is found in the deliveries.
     *
     * @param images            names of its images
     * @param resourceSelector  labels of its resources, e.g. {@code app=order}
     * @param deliverySelector  labels of its definitions of deliveries
     * @param deliveryInstance  name of its definition of deliveries
     */
    public record Assignment(List<String> images, String resourceSelector, String deliverySelector,
            String deliveryInstance) {

        /** Nothing named. */
        public static final Assignment NONE = new Assignment(null, null, null, null);

        /**
         * Copies.
         *
         * @param images           {@code null} becomes empty
         * @param resourceSelector {@code null} becomes empty
         * @param deliverySelector {@code null} becomes empty
         * @param deliveryInstance {@code null} becomes empty
         */
        public Assignment {
            images = images == null ? List.of() : List.copyOf(images);
            resourceSelector = resourceSelector == null ? "" : resourceSelector;
            deliverySelector = deliverySelector == null ? "" : deliverySelector;
            deliveryInstance = deliveryInstance == null ? "" : deliveryInstance;
        }
    }

    /**
     * The definition of an interface entry: the specification itself, or where it is, relative to the file of the
     * catalogue or as an address.
     *
     * @param inline whether the value is the specification itself
     * @param value  the specification or its location; not blank
     */
    public record Definition(boolean inline, String value) {

        /**
         * Validates.
         *
         * @param inline whether inline
         * @param value  not blank
         */
        public Definition {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("a definition needs a value");
            }
        }

        /**
         * Whether the value is an address, e.g. {@code https://example.org/openapi.yaml}.
         *
         * @return {@code true} for a location with a scheme
         */
        public boolean address() {
            return !inline && value.contains("://");
        }
    }
}
