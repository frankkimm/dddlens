package de.kimmlingen.dddlens.domain.analysis;

import java.util.Comparator;
import java.util.List;

/**
 * Agreement of the proposal with an existing configuration.
 *
 * @param population       types compared: all types in one of the two scopes, without enums
 * @param matching         types with the same effective roles
 * @param deviations       types with other roles, sorted by type
 * @param detailDeviations types with equal roles and other details, sorted by type and detail
 */
public record ComparisonResult(int population, int matching, List<RoleDeviation> deviations,
        List<DetailDeviation> detailDeviations) {

    /**
     * Validates the counts and sorts the lists.
     *
     * @param population       not negative
     * @param matching         between 0 and the population
     * @param deviations       {@code null} becomes empty
     * @param detailDeviations {@code null} becomes empty
     */
    public ComparisonResult {
        if (population < 0 || matching < 0 || matching > population) {
            throw new IllegalArgumentException("invalid counts: " + matching + " of " + population);
        }
        deviations = deviations == null ? List.of()
            : deviations.stream().sorted(Comparator.comparing(RoleDeviation::type)).toList();
        detailDeviations = detailDeviations == null ? List.of() : detailDeviations.stream()
            .sorted(Comparator.comparing(DetailDeviation::type).thenComparing(DetailDeviation::detail)).toList();
    }

    /**
     * Share of the types with the same roles.
     *
     * @return {@code matching / population}; {@code 1.0} without types
     */
    public double agreement() {
        return population == 0 ? 1.0 : (double) matching / population;
    }
}
