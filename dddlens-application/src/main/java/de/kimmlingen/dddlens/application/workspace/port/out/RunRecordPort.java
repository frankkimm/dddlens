package de.kimmlingen.dddlens.application.workspace.port.out;

import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import java.nio.file.Path;
import java.util.List;

/**
 * Keeps how the last run of each application of a workspace ended, in a file next to the entry page.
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
     * Writes the records, replacing the file.
     *
     * @param directory folder of the workspace
     * @param records   the records, sorted by application
     */
    void write(Path directory, List<RunRecord> records);
}
