package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collections;
import java.util.Objects;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Rendered diagram.
 *
 * @param spec        what was rendered
 * @param nomnoml     nomnoml text, empty for sequence diagrams
 * @param plantUml    PlantUML text
 * @param legendRoles roles shown in the diagram (for the legend)
 * @param sequence    the sequence of a sequence diagram, written as PlantUML when the diagram is completed; {@code null}
 *                    for other diagrams
 */
public record Diagram(DiagramSpec spec, String nomnoml, String plantUml, SortedSet<Role> legendRoles,
        Sequence sequence) {

    /**
     * Validates the components.
     *
     * @param spec        what was rendered
     * @param nomnoml     nomnoml text; {@code null} becomes empty
     * @param plantUml    PlantUML text; {@code null} becomes empty
     * @param legendRoles roles; {@code null} becomes empty
     * @param sequence    sequence or {@code null}
     */
    public Diagram {
        Objects.requireNonNull(spec, "spec");
        nomnoml = nomnoml == null ? "" : nomnoml;
        plantUml = plantUml == null ? "" : plantUml;
        legendRoles = Collections.unmodifiableSortedSet(
            legendRoles == null ? new TreeSet<>() : new TreeSet<>(legendRoles));
    }

    /**
     * Creates a diagram without sequence.
     *
     * @param spec        what was rendered
     * @param nomnoml     nomnoml text
     * @param plantUml    PlantUML text
     * @param legendRoles roles
     */
    public Diagram(final DiagramSpec spec, final String nomnoml, final String plantUml,
            final SortedSet<Role> legendRoles) {
        this(spec, nomnoml, plantUml, legendRoles, null);
    }

    /**
     * Creates a sequence diagram; its PlantUML text is written when the diagram is completed.
     *
     * @param spec     what is rendered
     * @param sequence the sequence
     * @return the diagram
     */
    public static Diagram of(final DiagramSpec spec, final Sequence sequence) {
        return new Diagram(spec, "", "", null, Objects.requireNonNull(sequence, "sequence"));
    }

    /**
     * Returns a copy with the given PlantUML text.
     *
     * @param text PlantUML text
     * @return the copy
     */
    public Diagram withPlantUml(final String text) {
        return new Diagram(spec, nomnoml, text, legendRoles, sequence);
    }

    /**
     * Returns a copy with the given display options.
     *
     * @param profile display options in effect
     * @return the copy
     */
    public Diagram withDisplay(final DisplayProfile profile) {
        return new Diagram(spec.withDisplay(profile), nomnoml, plantUml, legendRoles, sequence);
    }
}
