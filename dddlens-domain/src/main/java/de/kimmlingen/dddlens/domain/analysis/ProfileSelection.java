package de.kimmlingen.dddlens.domain.analysis;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Chooses the architecture profile from the assessments of all profiles. A profile given by the user wins. Otherwise
 * the best profile is chosen if its score reaches 0.60 and lies at least 0.05 above the second; if not, the best
 * profile still applies, but the proposal is partial.
 */
public final class ProfileSelection {

    /** Minimum score of a clearly chosen profile. */
    public static final double MINIMUM_SCORE = 0.60;

    /** Minimum distance of the best profile to the second. */
    public static final double MINIMUM_LEAD = 0.05;

    /** Tolerance for comparing scores that are computed from fractions. */
    private static final double EPSILON = 1e-9;

    /**
     * Chooses the profile.
     *
     * @param assessments assessments of all profiles, not empty
     * @param forced      name of the profile the user gave, {@code null} to choose by score
     * @return the chosen profile, the status and the ranking
     * @throws IllegalArgumentException if there is no assessment or the given profile is unknown; the message names
     *                                  the available profiles
     */
    public Selection select(final Collection<ProfileAssessment> assessments, final String forced) {
        if (assessments == null || assessments.isEmpty()) {
            throw new IllegalArgumentException("no architecture profile to choose from");
        }
        final List<ProfileAssessment> ranked = assessments.stream().sorted(ProfileAssessment.RANKING).toList();
        if (forced != null) {
            final boolean known = ranked.stream().anyMatch(assessment -> assessment.profile().equals(forced));
            if (!known) {
                throw new IllegalArgumentException("Unknown architecture profile '" + forced + "'; available: "
                    + ranked.stream().map(ProfileAssessment::profile).sorted().collect(Collectors.joining(", "))
                    + ".");
            }
            return new Selection(forced, true, AnalysisStatus.COMPLETE, ranked);
        }
        final ProfileAssessment best = ranked.getFirst();
        final double second = ranked.size() > 1 ? ranked.get(1).score() : 0;
        final boolean clear = best.score() + EPSILON >= MINIMUM_SCORE
            && best.score() - second + EPSILON >= MINIMUM_LEAD;
        return new Selection(best.profile(), false, clear ? AnalysisStatus.COMPLETE : AnalysisStatus.PARTIAL, ranked);
    }

    /**
     * Result of the choice.
     *
     * @param profile name of the chosen profile
     * @param forced  {@code true} if the user gave it
     * @param status  complete or partial
     * @param ranking assessments, best first
     */
    public record Selection(String profile, boolean forced, AnalysisStatus status, List<ProfileAssessment> ranking) {

        /**
         * Validates the result.
         *
         * @param profile not {@code null}
         * @param forced  any
         * @param status  not {@code null}
         * @param ranking {@code null} becomes empty
         */
        public Selection {
            Objects.requireNonNull(profile, "profile");
            Objects.requireNonNull(status, "status");
            ranking = ranking == null ? List.of() : List.copyOf(ranking);
        }
    }
}
