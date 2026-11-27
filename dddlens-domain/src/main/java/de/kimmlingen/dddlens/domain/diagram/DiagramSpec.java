package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * What to render.
 *
 * @param id        identifier, also the base file name
 * @param kind      kind of diagram
 * @param title     title shown in the overview page
 * @param focus     types the diagram centres on (aggregate, topic members, adapter group, service); empty for overviews
 * @param flowsFrom types whose outgoing call flows the diagram also shows (e.g. a synchronising service)
 * @param display   display options in effect for the diagram; not part of equality
 */
public record DiagramSpec(String id, DiagramKind kind, String title, List<TypeRef> focus, List<TypeRef> flowsFrom,
        DisplayProfile display) implements Comparable<DiagramSpec> {

    /**
     * Validates the components.
     *
     * @param id        identifier; must not be blank
     * @param kind      kind
     * @param title     title; {@code null} becomes the id
     * @param focus     focus types; {@code null} becomes empty
     * @param flowsFrom flow sources; {@code null} becomes empty
     * @param display   display options; {@code null} becomes {@link DisplayProfile#DEFAULTS}
     */
    public DiagramSpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        if (id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        title = title == null ? id : title;
        focus = focus == null ? List.of() : List.copyOf(focus);
        flowsFrom = flowsFrom == null ? List.of() : List.copyOf(flowsFrom);
        display = display == null ? DisplayProfile.DEFAULTS : display;
    }

    /**
     * Creates a specification with the default display options.
     *
     * @param id        identifier
     * @param kind      kind
     * @param title     title
     * @param focus     focus types
     * @param flowsFrom flow sources
     */
    public DiagramSpec(final String id, final DiagramKind kind, final String title, final List<TypeRef> focus,
            final List<TypeRef> flowsFrom) {
        this(id, kind, title, focus, flowsFrom, null);
    }

    /**
     * Creates a specification without flow sources.
     *
     * @param id    identifier
     * @param kind  kind
     * @param title title
     * @param focus focus types
     */
    public DiagramSpec(final String id, final DiagramKind kind, final String title, final List<TypeRef> focus) {
        this(id, kind, title, focus, null, null);
    }

    /**
     * Returns the family of the diagram.
     *
     * @return the family of its kind
     */
    public DiagramFamily family() {
        return DiagramFamily.of(kind);
    }

    /**
     * Returns this specification with other display options.
     *
     * @param profile display options in effect
     * @return the specification
     */
    public DiagramSpec withDisplay(final DisplayProfile profile) {
        return new DiagramSpec(id, kind, title, focus, flowsFrom, profile);
    }

    /**
     * Compares identifier, kind, title, focus and flow sources; the display options are not part of equality.
     *
     * @param other the other object
     * @return {@code true} if equal
     */
    @Override
    public boolean equals(final Object other) {
        return other instanceof DiagramSpec spec && id.equals(spec.id) && kind == spec.kind
            && title.equals(spec.title) && focus.equals(spec.focus) && flowsFrom.equals(spec.flowsFrom);
    }

    /**
     * Returns the hash code of identifier, kind, title, focus and flow sources.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Objects.hash(id, kind, title, focus, flowsFrom);
    }

    @Override
    public int compareTo(final DiagramSpec other) {
        final int byKind = kind.compareTo(other.kind);
        return byKind != 0 ? byKind : id.compareTo(other.id);
    }
}
