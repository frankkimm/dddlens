package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.out.RunRecordPort;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.RunRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads and writes {@value RunRecordPort#FILE_NAME}: one entry per application with its status and, after a
 * failure, the step and the cause.
 */
public class RunRecordAdapter implements RunRecordPort {

    private static final int FORMAT_VERSION = 1;

    private final ObjectMapper mapper = new ObjectMapper();

    private final ObjectWriter writer;

    /**
     * Creates the adapter; the file has line feeds on every system.
     */
    public RunRecordAdapter() {
        final DefaultIndenter indenter = new DefaultIndenter("  ", "\n");
        final DefaultPrettyPrinter printer = new DefaultPrettyPrinter()
            .withSeparators(Separators.createDefaultInstance().withObjectFieldValueSpacing(Separators.Spacing.AFTER));
        printer.indentObjectsWith(indenter);
        printer.indentArraysWith(indenter);
        this.writer = mapper.writer(printer);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<RunRecord> read(final Path directory) {
        final Path file = directory.resolve(FILE_NAME);
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            final JsonNode root = mapper.readTree(Files.readString(file, StandardCharsets.UTF_8));
            final List<RunRecord> records = new ArrayList<>();
            for (final JsonNode entry : root.path("applications")) {
                final boolean successful = "SUCCESS".equals(entry.path("status").asText());
                records.add(new RunRecord(entry.path("name").asText(), successful,
                    successful ? null : stage(entry.path("stage").asText()),
                    successful ? null : entry.path("message").asText("")));
            }
            return records;
        } catch (final IOException | IllegalArgumentException e) {
            return List.of();
        }
    }

    private static FailureStage stage(final String name) {
        try {
            return FailureStage.valueOf(name);
        } catch (final IllegalArgumentException e) {
            return FailureStage.values()[0];
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void write(final Path directory, final List<RunRecord> records) {
        final List<Entry> entries = records.stream().map(record -> new Entry(record.application(),
            record.successful() ? "SUCCESS" : "FAILED", record.stage() == null ? null : record.stage().name(),
            record.message())).toList();
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(FILE_NAME), writer.writeValueAsString(new Document(FORMAT_VERSION,
                entries)) + "\n", StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write "
                + directory.resolve(FILE_NAME) + ": " + e.getMessage(), e);
        }
    }

    /**
     * The file.
     *
     * @param formatVersion version of the format
     * @param applications  one entry per application
     */
    @JsonPropertyOrder({"formatVersion", "applications"})
    record Document(int formatVersion, List<Entry> applications) {
    }

    /**
     * One application.
     *
     * @param name    name
     * @param status  {@code SUCCESS} or {@code FAILED}
     * @param stage   failed step; left out after success
     * @param message cause; left out after success
     */
    @JsonPropertyOrder({"name", "status", "stage", "message"})
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Entry(String name, String status, String stage, String message) {
    }
}
