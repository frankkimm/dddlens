package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What the architecture page of an application is built from: the model of the run and what the run produced.
 *
 * @param model          the model with adapters, partitioning and findings
 * @param header         where the page comes from
 * @param basePackage    base package of the application; type names are shown relative to it
 * @param diagrams       the diagrams of the run
 * @param useCaseViews   the views of the use cases; {@code null} when they are switched off
 * @param unused         interfaces of the application without a known consumer; {@code null} outside of a workspace
 *                       with a system overview, where it cannot be known
 * @param sections       the sections to write
 * @param handovers      the paths over tables from the use cases that start them to a channel
 * @param systemPage     identifier of the overview page of the system the application belongs to; {@code null} when
 *                       no such page was written
 */
public record ApplicationPageInput(ArchitectureModel model, PageHeader header, String basePackage,
        List<DiagramSpec> diagrams, List<UseCaseView> useCaseViews, List<UnusedInterface> unused,
        Set<SectionId> sections, List<HandoverDerivation.HandoverPath> handovers, String systemPage) {

    /**
     * Validates the components and copies the lists.
     *
     * @param model        model; required
     * @param header       origin; required
     * @param basePackage  base package or {@code null}
     * @param diagrams     diagrams or {@code null}
     * @param useCaseViews views or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param sections     sections or {@code null} for all
     * @param handovers    handover paths; {@code null} becomes empty
     * @param systemPage   page of the system or {@code null}
     */
    public ApplicationPageInput {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(header, "header");
        diagrams = diagrams == null ? List.of() : List.copyOf(diagrams);
        useCaseViews = useCaseViews == null ? null : List.copyOf(useCaseViews);
        unused = unused == null ? null : List.copyOf(unused);
        sections = sections == null ? EnumSet.allOf(SectionId.class) : Set.copyOf(sections);
        handovers = handovers == null ? List.of() : List.copyOf(handovers);
    }

    /**
     * Creates the input without handover paths.
     *
     * @param model        model; required
     * @param header       origin; required
     * @param basePackage  base package or {@code null}
     * @param diagrams     diagrams or {@code null}
     * @param useCaseViews views or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param sections     sections or {@code null} for all
     */
    public ApplicationPageInput(final ArchitectureModel model, final PageHeader header, final String basePackage,
            final List<DiagramSpec> diagrams, final List<UseCaseView> useCaseViews,
            final List<UnusedInterface> unused, final Set<SectionId> sections) {
        this(model, header, basePackage, diagrams, useCaseViews, unused, sections, null, null);
    }

    /**
     * Creates the input without a page of the system.
     *
     * @param model        model; required
     * @param header       origin; required
     * @param basePackage  base package or {@code null}
     * @param diagrams     diagrams or {@code null}
     * @param useCaseViews views or {@code null}
     * @param unused       unused interfaces or {@code null}
     * @param sections     sections or {@code null} for all
     * @param handovers    handover paths; {@code null} becomes empty
     */
    public ApplicationPageInput(final ArchitectureModel model, final PageHeader header, final String basePackage,
            final List<DiagramSpec> diagrams, final List<UseCaseView> useCaseViews,
            final List<UnusedInterface> unused, final Set<SectionId> sections,
            final List<HandoverDerivation.HandoverPath> handovers) {
        this(model, header, basePackage, diagrams, useCaseViews, unused, sections, handovers, null);
    }

    /**
     * Returns the input with the page of the system the application belongs to.
     *
     * @param page identifier of the overview page of the system; {@code null} for none
     * @return the input
     */
    public ApplicationPageInput withSystemPage(final String page) {
        return new ApplicationPageInput(model, header, basePackage, diagrams, useCaseViews, unused, sections,
            handovers, page);
    }
}
