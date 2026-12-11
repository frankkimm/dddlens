package de.kimmlingen.dddlens.application.correction.port.out;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import java.nio.file.Path;

/**
 * Changes single entries of a configuration file as text, so that everything else in it stays as it is.
 */
public interface ConfigurationEditPort {

    /**
     * Reads a configuration file for a change.
     *
     * @param file the file
     * @return its content with fingerprint
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if it cannot be read
     */
    EditableText read(Path file);

    /**
     * Applies a change to the content and checks that the result is a valid configuration; nothing is written.
     *
     * @param current the content as read
     * @param change  the change
     * @return the changed content
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION}, naming line and
     *     column, if the content or the result is no valid configuration or the change does not fit it
     */
    String edit(EditableText current, ConfigurationChange change);

    /**
     * Reads content as the configuration it would be in the place of a file, e.g. a change before it is saved.
     *
     * @param file the file whose place the content takes
     * @param text the content
     * @return the configuration
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_CONFIGURATION} if it is invalid
     */
    DddlensConfiguration configuration(Path file, String text);

    /**
     * Writes new content, but only while the file still has the content it was read with; the file is replaced at
     * once, so that it is never half written.
     *
     * @param file        the file
     * @param fingerprint fingerprint of the content the change is based on
     * @param text        the new content
     * @return the content now in the file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since,
     *     with {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED} if it cannot be
     *     written
     */
    EditableText write(Path file, String fingerprint, String text);
}
