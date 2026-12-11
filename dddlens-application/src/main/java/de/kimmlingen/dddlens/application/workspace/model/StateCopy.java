package de.kimmlingen.dddlens.application.workspace.model;

import java.nio.file.Path;
import java.time.Instant;

/**
 * A copy of a state of a project in the folder for copies of a workspace.
 *
 * @param folder   the folder of the copy
 * @param project  name of the project folder the copy belongs to
 * @param commit   full commit of the copy, or {@code null} if it cannot be read
 * @param bytes    size on disk
 * @param lastUsed when a run or comparison used it last
 */
public record StateCopy(Path folder, String project, String commit, long bytes, Instant lastUsed) {
}
