package de.kimmlingen.dddlens.application.comparison.service;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.DirectorySource;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.FileSource;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource.TextSource;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffExportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.DiffReportPort;
import de.kimmlingen.dddlens.application.comparison.port.out.ModelExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.SystemExportReaderPort;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.ModelDiffService;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.output.Document;
import java.nio.file.Path;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Shared steps of the comparisons: reading exports, comparing them, checking the conditions and writing report and
 * result. The comparison itself is domain logic in {@link ModelDiffService} and {@link SystemDiffService}.
 */
public class DiffService {

    /** File names of the model export in both naming schemes, in the order they are looked for. */
    public static final List<String> EXPORT_FILES = List.of("model.json", "modell.json");

    /** File name of the export of the system overview. */
    public static final String SYSTEM_FILE = "system.json";

    private final ModelExportReaderPort modelReader;

    private final SystemExportReaderPort systemReader;

    private final TextFilePort files;

    private final DiffReportPort report;

    private final DiffExportPort export;

    private final ModelDiffService models = new ModelDiffService();

    private final SystemDiffService systems = new SystemDiffService();

    /**
     * Creates the service.
     *
     * @param modelReader  reads model exports
     * @param systemReader reads exports of the system overview
     * @param files        reads exports and writes the results
     * @param report       writes the report
     * @param export       writes the machine-readable result
     */
    public DiffService(final ModelExportReaderPort modelReader, final SystemExportReaderPort systemReader,
            final TextFilePort files, final DiffReportPort report, final DiffExportPort export) {
        this.modelReader = Objects.requireNonNull(modelReader, "modelReader");
        this.systemReader = Objects.requireNonNull(systemReader, "systemReader");
        this.files = Objects.requireNonNull(files, "files");
        this.report = Objects.requireNonNull(report, "report");
        this.export = Objects.requireNonNull(export, "export");
    }

    /**
     * Reads a model export from its source.
     *
     * @param source file, output directory or content
     * @return the export
     * @throws DddlensException with {@link DddlensException#INVALID_INPUT} if the export is missing or invalid
     */
    public ExportedModel read(final ModelSource source) {
        return switch (source) {
            case FileSource file -> modelReader.read(files.read(file.file()).orElseThrow(() -> invalid(
                "Model export not found: " + file.label())), file.label());
            case DirectorySource directory -> modelReader.read(readExport(directory.directory()).orElseThrow(
                () -> invalid("No model export (" + String.join(" or ", EXPORT_FILES) + ") in " + directory.label())),
                directory.label());
            case TextSource text -> modelReader.read(text.json(), text.label());
        };
    }

    /**
     * Reads a model export from content already read, e.g. from a commit.
     *
     * @param json  the content
     * @param label name of the state
     * @return the export
     */
    public ExportedModel readModel(final String json, final String label) {
        return modelReader.read(json, label);
    }

    /**
     * Reads the export of a system overview from content already read.
     *
     * @param json  the content
     * @param label name of the state
     * @return the export
     */
    public ExportedSystem readSystem(final String json, final String label) {
        return systemReader.read(json, label);
    }

    /**
     * Reads the model export of an output directory from the file system.
     *
     * @param directory the output directory
     * @return the content of {@code model.json} or {@code modell.json}; empty if there is none
     */
    public Optional<String> readExport(final Path directory) {
        for (final String name : EXPORT_FILES) {
            final Optional<String> content = files.read(directory.resolve(name));
            if (content.isPresent()) {
                return content;
            }
        }
        return Optional.empty();
    }

    /**
     * Reads a file from the file system.
     *
     * @param file the file
     * @return the content; empty if it does not exist
     */
    public Optional<String> readFile(final Path file) {
        return files.read(file);
    }

    /**
     * Compares two model exports.
     *
     * @param from the older state
     * @param to   the newer state
     * @return the changes
     */
    public ModelDiff compare(final ExportedModel from, final ExportedModel to) {
        return models.compare(from, to);
    }

    /**
     * Compares two system overviews.
     *
     * @param from the older state
     * @param to   the newer state
     * @return the changes
     */
    public SystemDiff compare(final ExportedSystem from, final ExportedSystem to) {
        return systems.compare(from, to);
    }

    /**
     * Checks which of the requested conditions are met.
     *
     * @param conditions          requested conditions
     * @param diffs               comparisons of applications
     * @param system              comparison of the system overview or {@code null}
     * @param applicationsChanged number of applications added or removed, counted as changes for {@code any}
     * @return met conditions with the number of changes meeting them, in the order of the conditions
     */
    public Map<DiffCondition, Integer> metConditions(final Set<DiffCondition> conditions,
            final Collection<ModelDiff> diffs, final SystemDiff system, final int applicationsChanged) {
        final Map<DiffCondition, Integer> met = new EnumMap<>(DiffCondition.class);
        for (final DiffCondition condition : conditions) {
            final int count = condition.count(diffs, system)
                + (condition == DiffCondition.ANY ? applicationsChanged : 0);
            if (count > 0) {
                met.put(condition, count);
            }
        }
        return met;
    }

    /**
     * Writes report and result of the comparison of two exports and checks the conditions.
     *
     * @param diff       the comparison
     * @param conditions requested conditions
     * @param output     where and how to write
     * @return the result
     */
    public ModelDiffResult finish(final ModelDiff diff, final Set<DiffCondition> conditions,
            final DiffOutput output) {
        final Map<DiffCondition, Integer> met = metConditions(conditions, List.of(diff), null, 0);
        final Document reportDocument = report.render(diff, output, met);
        final Document exportDocument = export.export(diff, met);
        return new ModelDiffResult(diff, reportDocument, exportDocument, write(output, reportDocument,
            exportDocument), met);
    }

    /**
     * Writes report and result of the comparison of two states of a workspace and checks the conditions.
     *
     * @param diff       the comparison without report and result
     * @param conditions requested conditions
     * @param output     where and how to write
     * @return the completed comparison
     */
    public WorkspaceDiff finish(final WorkspaceDiff diff, final Set<DiffCondition> conditions,
            final DiffOutput output) {
        final Map<DiffCondition, Integer> met = metConditions(conditions, diff.diffs(), diff.system(),
            diff.addedOrRemovedApplications());
        final Document reportDocument = report.render(diff, output, met);
        final Document exportDocument = export.export(diff, met);
        return diff.completed(reportDocument, exportDocument, write(output, reportDocument, exportDocument), met);
    }

    private List<Path> write(final DiffOutput output, final Document reportDocument, final Document exportDocument) {
        return output.writesFiles() ? files.write(output.directory(), List.of(reportDocument, exportDocument))
            : List.of();
    }

    /**
     * Creates the exception for invalid input of a comparison.
     *
     * @param message the message
     * @return the exception
     */
    public static DddlensException invalid(final String message) {
        return new DddlensException(DddlensException.INVALID_INPUT, message);
    }
}
