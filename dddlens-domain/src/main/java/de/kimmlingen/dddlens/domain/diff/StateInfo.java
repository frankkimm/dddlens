package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportedModel;

/**
 * One of the two compared states as named in the report.
 *
 * @param label              name of the state, e.g. a file or a commit
 * @param generatorVersion   dddlens version that wrote the export; {@code null} if unknown
 * @param applicationVersion version of the application; {@code null} if unknown
 * @param revision           commit the export was made from; {@code null} if unknown
 */
public record StateInfo(String label, String generatorVersion, String applicationVersion, String revision) {

    /**
     * Takes the information from an export.
     *
     * @param model the export
     * @return the information
     */
    public static StateInfo of(final ExportedModel model) {
        return new StateInfo(model.label(), model.generatorVersion(), model.application().version(),
            model.application().revisionCommit());
    }
}
