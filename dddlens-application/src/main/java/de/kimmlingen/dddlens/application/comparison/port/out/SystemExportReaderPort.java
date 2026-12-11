package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;

/**
 * Reads the export of a system overview ({@code system.json}) back.
 */
public interface SystemExportReaderPort {

    /**
     * Reads an export. Unknown fields and values are tolerated.
     *
     * @param json  content of the export
     * @param label name of the state for messages
     * @return the export
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the content is no valid export or has a
     *     newer format version than this dddlens knows
     */
    ExportedSystem read(String json, String label);
}
