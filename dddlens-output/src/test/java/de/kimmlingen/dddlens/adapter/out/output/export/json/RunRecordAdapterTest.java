package de.kimmlingen.dddlens.adapter.out.output.export.json;

import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RunRecordAdapter")
class RunRecordAdapterTest {

    private final RunRecordAdapter adapter = new RunRecordAdapter();

    @TempDir
    private Path directory;

    @Test
    @DisplayName("writes the records without time and reads them back")
    void shouldWriteAndRead() throws IOException {
        final List<RunRecord> records = List.of(new RunRecord("billing", false, FailureStage.BUILD, "exit code 1"),
            new RunRecord("order", true, null, null));

        adapter.write(directory, records);

        assertThat(Files.readString(directory.resolve("dddlens-run.json"), StandardCharsets.UTF_8)).isEqualTo("""
            {
              "formatVersion": 1,
              "applications": [
                {
                  "name": "billing",
                  "status": "FAILED",
                  "stage": "BUILD",
                  "message": "exit code 1"
                },
                {
                  "name": "order",
                  "status": "SUCCESS"
                }
              ]
            }
            """);
        assertThat(adapter.read(directory)).isEqualTo(records);
    }

    @Test
    @DisplayName("reads nothing from a missing or broken file")
    void shouldReadNothingWithoutAFile() throws IOException {
        assertThat(adapter.read(directory)).isEmpty();
        Files.writeString(directory.resolve("dddlens-run.json"), "{ broken", StandardCharsets.UTF_8);
        assertThat(adapter.read(directory)).isEmpty();
    }
}
