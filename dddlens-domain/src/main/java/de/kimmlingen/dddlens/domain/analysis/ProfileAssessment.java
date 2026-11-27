package de.kimmlingen.dddlens.domain.analysis;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * How well an architecture profile fits the application.
 *
 * @param profile         name of the profile, e.g. {@code hexagonal}
 * @param coverage        share of the types in the proposed scope that get a candidate, {@code 0..1}
 * @param characteristics the checked characteristics
 */
public record ProfileAssessment(String profile, double coverage, List<ProfileCharacteristic> characteristics) {

    /** Best score first, then by name. */
    public static final Comparator<ProfileAssessment> RANKING = Comparator
        .comparingDouble(ProfileAssessment::score).reversed().thenComparing(ProfileAssessment::profile);

    /**
     * Validates the assessment.
     *
     * @param profile         not blank
     * @param coverage        between 0 and 1
     * @param characteristics {@code null} becomes empty
     */
    public ProfileAssessment {
        Objects.requireNonNull(profile, "profile");
        if (profile.isBlank()) {
            throw new IllegalArgumentException("an assessment needs the name of its profile");
        }
        if (coverage < 0 || coverage > 1 || Double.isNaN(coverage)) {
            throw new IllegalArgumentException("coverage must be between 0 and 1: " + coverage);
        }
        characteristics = characteristics == null ? List.of() : List.copyOf(characteristics);
    }

    /**
     * Score of the profile: coverage times the share of fulfilled mandatory characteristics. Without mandatory
     * characteristics the score is the coverage; with an excluding characteristic not fulfilled it is 0.
     *
     * @return the score, {@code 0..1}
     */
    public double score() {
        if (characteristics.stream().anyMatch(characteristic -> characteristic.excluding()
            && !characteristic.fulfilled())) {
            return 0;
        }
        final List<ProfileCharacteristic> mandatory = characteristics.stream()
            .filter(ProfileCharacteristic::mandatory).toList();
        if (mandatory.isEmpty()) {
            return coverage;
        }
        final long fulfilled = mandatory.stream().filter(ProfileCharacteristic::fulfilled).count();
        return coverage * fulfilled / mandatory.size();
    }
}
