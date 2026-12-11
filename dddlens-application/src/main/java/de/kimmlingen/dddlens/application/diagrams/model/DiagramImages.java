package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.List;
import java.util.Objects;

/**
 * A diagram of a run with the images written of it, for the model export: a reader finds the image of an element
 * without deriving file names.
 *
 * @param kind     kind of diagram, e.g. {@code DOMAIN_AGGREGATE}, {@code USE_CASE}, {@code SEQUENCE}
 * @param id       identifier, the base file name
 * @param title    title
 * @param subject  what it shows: the qualified name of the type it centres on, the name of the part for the diagram
 *                 of a part; {@code null} for overviews
 * @param nomnoml  image from nomnoml, relative to the output directory with {@code /}; {@code null} without
 * @param plantUml image from PlantUML, relative to the output directory with {@code /}; {@code null} without
 * @param types    qualified names of all types it centres on when there are several, e.g. the adapters of a group;
 *                 empty otherwise
 * @param implemented qualified names of the interfaces and ports the adapters a diagram of adapters shows implement;
 *                 empty for other diagrams
 */
public record DiagramImages(String kind, String id, String title, String subject, String nomnoml, String plantUml,
        List<String> types, List<String> implemented) {

    /**
     * Validates the components and copies the types.
     *
     * @param kind     not {@code null}
     * @param id       not {@code null}
     * @param title    title or {@code null}
     * @param subject  subject or {@code null}
     * @param nomnoml  image or {@code null}
     * @param plantUml image or {@code null}
     * @param types    types; {@code null} becomes empty
     * @param implemented interfaces and ports; {@code null} becomes empty
     */
    public DiagramImages {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(id, "id");
        types = types == null ? List.of() : List.copyOf(types);
        implemented = implemented == null ? List.of() : List.copyOf(implemented);
    }

    /**
     * Creates a diagram without implemented interfaces.
     *
     * @param kind     not {@code null}
     * @param id       not {@code null}
     * @param title    title or {@code null}
     * @param subject  subject or {@code null}
     * @param nomnoml  image or {@code null}
     * @param plantUml image or {@code null}
     * @param types    types; {@code null} becomes empty
     */
    public DiagramImages(final String kind, final String id, final String title, final String subject,
            final String nomnoml, final String plantUml, final List<String> types) {
        this(kind, id, title, subject, nomnoml, plantUml, types, null);
    }

    /**
     * Creates a diagram that centres on one type at most.
     *
     * @param kind     not {@code null}
     * @param id       not {@code null}
     * @param title    title or {@code null}
     * @param subject  subject or {@code null}
     * @param nomnoml  image or {@code null}
     * @param plantUml image or {@code null}
     */
    public DiagramImages(final String kind, final String id, final String title, final String subject,
            final String nomnoml, final String plantUml) {
        this(kind, id, title, subject, nomnoml, plantUml, null, null);
    }
}
