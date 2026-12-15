package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import de.kimmlingen.dddlens.domain.workspace.SystemRunRecord;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Keeps how the last run of each application of a workspace ended, and how its last system overview ended, in a file
 * next to the entry page.
 */
public interface RunRecordPort {

    /** Name of the file in the folder of the workspace. */
    String FILE_NAME = "dddlens-run.json";

    /**
     * Reads the records.
     *
     * @param directory folder of the workspace
     * @return the records; empty if there is no file yet or it cannot be read
     */
    List<RunRecord> read(Path directory);

    /**
     * Writes the records, replacing the file; the record of the system overview stays as it was.
     *
     * @param directory folder of the workspace
     * @param records   the records, sorted by application
     */
    void write(Path directory, List<RunRecord> records);

    /**
     * Reads how the last system overview ended.
     *
     * @param directory folder of the workspace
     * @return the record; empty if no run made an overview yet, e.g. in a file of an earlier version
     */
    default Optional<SystemRunRecord> readSystem(final Path directory) {
        return Optional.empty();
    }

    /**
     * Writes the records of the applications and of the system overview, replacing the file.
     *
     * @param directory folder of the workspace
     * @param records   the records, sorted by application
     * @param system    how the system overview ended; {@code null} for none
     */
    default void write(final Path directory, final List<RunRecord> records, final SystemRunRecord system) {
        write(directory, records);
    }
}
