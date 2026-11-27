package de.kimmlingen.dddlens.application.model;

import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.UseCaseKinds;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Environment of diagram rendering.
 *
 * @param configuration   project configuration
 * @param input           class input
 * @param enhancedClasses directory with woven copies, placed in front of the original classes
 * @param placements      layer and module of the types, for the abbreviations in front of the class names
 * @param provenance      versions of application and dddlens, for the footer of the diagrams
 * @param useCaseViews    views of the use cases of the run, for report and export; empty before they are computed
 *                        or when they are switched off
 * @param useCaseKinds    whether the use cases read, as decided from what they reach; none before the views are
 *                        computed or when they are switched off
 */
public record RenderingEnvironment(DddlensConfiguration configuration, AnalysisInput input, Path enhancedClasses,
        SortedMap<TypeRef, TypePlacement> placements, Provenance provenance, List<UseCaseView> useCaseViews,
        UseCaseKinds useCaseKinds) {

    /**
     * Validates the components.
     *
     * @param configuration   configuration
     * @param input           class input
     * @param enhancedClasses directory of woven copies
     * @param placements      placements; {@code null} becomes empty
     * @param provenance      versions; {@code null} becomes unknown
     * @param useCaseViews    views; {@code null} becomes empty
     * @param useCaseKinds    kinds; {@code null} becomes none
     */
    public RenderingEnvironment {
        Objects.requireNonNull(configuration, "configuration");
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(enhancedClasses, "enhancedClasses");
        placements = Collections.unmodifiableSortedMap(
            placements == null ? new TreeMap<>() : new TreeMap<>(placements));
        provenance = provenance == null ? Provenance.UNKNOWN : provenance;
        useCaseViews = useCaseViews == null ? List.of() : List.copyOf(useCaseViews);
        useCaseKinds = useCaseKinds == null ? UseCaseKinds.none() : useCaseKinds;
    }

    /**
     * Creates an environment without decided kinds of the use cases.
     *
     * @param configuration   configuration
     * @param input           class input
     * @param enhancedClasses directory of woven copies
     * @param placements      placements
     * @param provenance      versions
     * @param useCaseViews    views
     */
    public RenderingEnvironment(final DddlensConfiguration configuration, final AnalysisInput input,
            final Path enhancedClasses, final SortedMap<TypeRef, TypePlacement> placements,
            final Provenance provenance, final List<UseCaseView> useCaseViews) {
        this(configuration, input, enhancedClasses, placements, provenance, useCaseViews, null);
    }

    /**
     * Creates an environment without views of the use cases.
     *
     * @param configuration   configuration
     * @param input           class input
     * @param enhancedClasses directory of woven copies
     * @param placements      placements
     * @param provenance      versions
     */
    public RenderingEnvironment(final DddlensConfiguration configuration, final AnalysisInput input,
            final Path enhancedClasses, final SortedMap<TypeRef, TypePlacement> placements,
            final Provenance provenance) {
        this(configuration, input, enhancedClasses, placements, provenance, null);
    }

    /**
     * Creates an environment without placements and versions.
     *
     * @param configuration   configuration
     * @param input           class input
     * @param enhancedClasses directory of woven copies
     */
    public RenderingEnvironment(final DddlensConfiguration configuration, final AnalysisInput input,
            final Path enhancedClasses) {
        this(configuration, input, enhancedClasses, null, null, null);
    }

    /**
     * Returns the same environment with the views of the use cases.
     *
     * @param views the views
     * @return the environment
     */
    public RenderingEnvironment withUseCaseViews(final List<UseCaseView> views) {
        return new RenderingEnvironment(configuration, input, enhancedClasses, placements, provenance, views,
            useCaseKinds);
    }

    /**
     * Returns the same environment with the kinds of the use cases.
     *
     * @param kinds whether the use cases read
     * @return the environment
     */
    public RenderingEnvironment withUseCaseKinds(final UseCaseKinds kinds) {
        return new RenderingEnvironment(configuration, input, enhancedClasses, placements, provenance, useCaseViews,
            kinds);
    }
}
