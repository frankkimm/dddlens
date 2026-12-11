package de.kimmlingen.dddlens.application.comparison.port.out;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.export.ExportedModel;

/**
 * Reads a model export back, also one written by an earlier dddlens version of the same format version.
 */
public interface ModelExportReaderPort {

    /**
     * Reads an export. Unknown fields and values are tolerated; missing optional sections stay empty.
     *
     * @param json  content of the export
     * @param label name of the state for messages, e.g. the file or the commit
     * @return the export
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the content is no valid export or has a
     *     newer format version than this dddlens knows; the message names the label
     */
    ExportedModel read(String json, String label);
}
