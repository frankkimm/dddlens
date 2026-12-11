package de.kimmlingen.dddlens.domain.convention;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * What the conventions did in a run, for the report: their effects, the switched off ones, the entries of the
 * configuration they cover and the entries they added to it.
 *
 * @param added       entries a convention added to the configuration of the run, e.g. an ignored package or the
 *                    package of an adapter the file does not name
 * @param effects     effects of the conventions that decided something
 * @param switchedOff conventions the configuration switches off
 * @param redundant   entries of the configuration a convention covers already
 */
public record ConventionReport(List<ConventionEntry> added, List<ConventionEffect> effects,
        Set<Convention> switchedOff, List<RedundantEntry> redundant) {

    /** Nothing to report. */
    public static final ConventionReport NONE = new ConventionReport(null, null, null, null);

    /**
     * Copies the lists and sorts the redundant entries.
     *
     * @param added       added entries; {@code null} becomes empty
     * @param effects     effects; {@code null} becomes empty
     * @param switchedOff switched off conventions; {@code null} becomes empty
     * @param redundant   redundant entries; {@code null} becomes empty
     */
    public ConventionReport {
        added = added == null ? List.of() : List.copyOf(added);
        effects = effects == null ? List.of() : List.copyOf(effects);
        switchedOff = switchedOff == null || switchedOff.isEmpty() ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(switchedOff));
        redundant = redundant == null ? List.of() : redundant.stream().sorted().distinct().toList();
    }

    /**
     * Creates a report of the entries the reading of the file added, before the model is built.
     *
     * @param added added entries
     * @return the report
     */
    public static ConventionReport ofAdded(final List<ConventionEntry> added) {
        return new ConventionReport(added, null, null, null);
    }

    /**
     * Tells whether there is anything to report in the report of the run.
     *
     * @return {@code true} without effects, switched off conventions and redundant entries; the added entries show
     *         in the effective configuration, not in the report
     */
    public boolean isEmpty() {
        return effects.isEmpty() && switchedOff.isEmpty() && redundant.isEmpty();
    }
}
