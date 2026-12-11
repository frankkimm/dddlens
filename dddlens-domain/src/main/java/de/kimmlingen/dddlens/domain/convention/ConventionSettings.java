package de.kimmlingen.dddlens.domain.convention;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Which conventions hold in a run: all, unless the configuration switches some off; the architecture profile whose
 * rules hold, if the configuration names one; and, once the model is built, what the conventions did.
 *
 * @param switchedOff the conventions switched off
 * @param profile     the architecture profile named in the configuration; {@code null} lets dddlens choose the one
 *                    that fits best
 * @param report      what the conventions did in the run; {@link ConventionReport#NONE} before the model is built
 */
public record ConventionSettings(Set<Convention> switchedOff, String profile, ConventionReport report) {

    /** All conventions hold, the profile is chosen. */
    public static final ConventionSettings ALL = new ConventionSettings(null, null, null);

    /**
     * Copies the set.
     *
     * @param switchedOff switched off conventions; {@code null} for none
     * @param profile     named profile; {@code null} or blank to choose one
     * @param report      what the conventions did; {@code null} for nothing yet
     */
    public ConventionSettings {
        switchedOff = switchedOff == null || switchedOff.isEmpty() ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(switchedOff));
        profile = profile == null || profile.isBlank() ? null : profile;
        report = report == null ? ConventionReport.NONE : report;
    }

    /**
     * Creates settings with a named profile, before the model is built.
     *
     * @param switchedOff switched off conventions; {@code null} for none
     * @param profile     named profile; {@code null} or blank to choose one
     */
    public ConventionSettings(final Set<Convention> switchedOff, final String profile) {
        this(switchedOff, profile, null);
    }

    /**
     * Creates settings without a named profile.
     *
     * @param switchedOff switched off conventions; {@code null} for none
     */
    public ConventionSettings(final Set<Convention> switchedOff) {
        this(switchedOff, null, null);
    }

    /**
     * Tells whether a convention holds.
     *
     * @param convention the convention
     * @return {@code true} unless it is switched off
     */
    public boolean holds(final Convention convention) {
        return !switchedOff.contains(convention);
    }

    /**
     * Returns these settings with what the conventions did in the run.
     *
     * @param done the report
     * @return the settings
     */
    public ConventionSettings withReport(final ConventionReport done) {
        return new ConventionSettings(switchedOff, profile, done);
    }
}
