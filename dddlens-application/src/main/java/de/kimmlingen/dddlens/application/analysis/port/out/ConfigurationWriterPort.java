package de.kimmlingen.dddlens.application.analysis.port.out;

import de.kimmlingen.dddlens.application.analysis.model.ConfigurationDraft;
import java.nio.file.Path;

/**
 * Writes configuration files with comments. An existing configuration is never overwritten; only proposal files
 * ({@value #PROPOSAL_FILE}) are replaced.
 */
public interface ConfigurationWriterPort {

    /** File name of a proposal, which may be replaced. */
    String PROPOSAL_FILE = "dddlens.proposed.yaml";

    /**
     * Writes a configuration. Before it is stored, the text is read back and compared with the draft.
     *
     * @param draft the configuration with its comments
     * @param file  the target; must not exist unless it is a proposal file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_EXISTS} if the target exists and is
     *     not a proposal file, with {@link de.kimmlingen.dddlens.application.error.DddlensException#OUTPUT_FAILED}
     *     if it cannot be written or read back
     */
    void write(ConfigurationDraft draft, Path file);

    /**
     * Removes an obsolete proposal file; a missing file is no error.
     *
     * @param file the proposal file
     * @throws IllegalArgumentException if the file is not a proposal file
     */
    void removeProposal(Path file);
}
