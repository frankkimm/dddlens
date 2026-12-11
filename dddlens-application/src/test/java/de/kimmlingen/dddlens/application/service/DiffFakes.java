package de.kimmlingen.dddlens.application.service;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffReportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.comparison.service.DiffService;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Stand-ins for the ports of the comparison. Exports are written as text {@code TYPE=ROLE;TYPE=ROLE}, systems as
 * {@code system:NAME,NAME}, so that tests can state states briefly.
 */
public final class DiffFakes {

    private DiffFakes() {
    }

    /**
     * Reads the short form of an export.
     *
     * @return the reader
     */
    public static ModelExportReaderPort modelReader() {
        return (json, label) -> {
            final List<ExportedType> types = new ArrayList<>();
            for (final String entry : json.isBlank() ? new String[0] : json.split(";")) {
                final String[] parts = entry.split("=");
                types.add(new ExportedType("com.example." + parts[0], "CLASS", List.of(new ExportedRole("DDD",
                    parts[1], "YAML_RULE", "rule", 0, new TreeMap<>(), List.of())), null, null, null));
            }
            return new ExportedModel(label, 1, "0.1.0", "en", new ExportedApplication("com.example", null, null,
                null, null, false), types, null, null, null);
        };
    }

    /**
     * Reads the short form of a system overview.
     *
     * @return the reader
     */
    public static SystemExportReaderPort systemReader() {
        return (json, label) -> new ExportedSystem(label, 1, Arrays.stream(json.substring("system:".length())
            .split(",")).filter(name -> !name.isBlank()).map(name -> new Participant(name, "application", "analysed"))
            .toList(), null, null);
    }

    /**
     * Writes the report as list of the changed type names.
     *
     * @return the report port
     */
    public static DiffReportPort report() {
        return new DiffReportPort() {

            @Override
            public Document render(final ModelDiff diff, final DiffOutput output,
                    final Map<DiffCondition, Integer> failed) {
                return new Document(DiffOutput.REPORT_FILE, output.language() + ":" + diff.types().size() + ":"
                    + failed.keySet());
            }

            @Override
            public Document render(final WorkspaceDiff diff, final DiffOutput output,
                    final Map<DiffCondition, Integer> failed) {
                return new Document(DiffOutput.REPORT_FILE, "workspace:" + diff.applications().size() + ":"
                    + failed.keySet());
            }
        };
    }

    /**
     * Writes the result as number of changes.
     *
     * @return the export port
     */
    public static DiffExportPort export() {
        return new DiffExportPort() {

            @Override
            public Document export(final ModelDiff diff, final Map<DiffCondition, Integer> failed) {
                return new Document(DiffOutput.EXPORT_FILE, "{" + diff.summary().total() + "}");
            }

            @Override
            public Document export(final WorkspaceDiff diff, final Map<DiffCondition, Integer> failed) {
                return new Document(DiffOutput.EXPORT_FILE, "{workspace}");
            }
        };
    }

    /**
     * Files in memory.
     */
    public static final class Files implements TextFilePort {

        private final Map<Path, String> content = new HashMap<>();

        private final Map<Path, String> written = new TreeMap<>();

        /**
         * Puts a file.
         *
         * @param file the file
         * @param text its content
         * @return these files
         */
        public Files with(final Path file, final String text) {
            content.put(file.toAbsolutePath().normalize(), text);
            return this;
        }

        /**
         * Returns the written files.
         *
         * @return content per file
         */
        public Map<Path, String> written() {
            return written;
        }

        @Override
        public Optional<String> read(final Path file) {
            return Optional.ofNullable(content.get(file.toAbsolutePath().normalize()));
        }

        @Override
        public List<Path> write(final Path directory, final List<Document> documents) {
            final List<Path> files = new ArrayList<>();
            documents.forEach(document -> {
                final Path file = directory.resolve(document.fileName());
                written.put(file, document.content());
                files.add(file);
            });
            return files;
        }
    }

    /**
     * Creates the service with the stand-ins.
     *
     * @param files the files
     * @return the service
     */
    public static DiffService service(final Files files) {
        return new DiffService(modelReader(), systemReader(), files, report(), export());
    }
}
