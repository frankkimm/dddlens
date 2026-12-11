package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.comparison.model.AnalysedState;
import de.kimmlingen.dddlens.application.comparison.model.ApplicationDiff;
import de.kimmlingen.dddlens.application.comparison.model.CodeStatesDiff;
import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelDiffResult;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.application.comparison.model.WorkspaceDiff;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareCodeStatesCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareModelsUseCase;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceCommand;
import de.kimmlingen.dddlens.application.comparison.port.in.CompareWorkspaceUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import de.kimmlingen.dddlens.domain.diff.ModelDiff;
import de.kimmlingen.dddlens.domain.diff.ModelDiffService;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiffCommand")
class DiffCommandTest {

    private final StringWriter out = new StringWriter();

    private final StringWriter err = new StringWriter();

    private final List<CompareModelsCommand> models = new ArrayList<>();

    private final List<CompareWorkspaceCommand> workspaces = new ArrayList<>();

    @TempDir
    private Path temp;

    private static ModelDiff diff(final boolean changed) {
        final ExportedModel before = new ExportedModel("a", 1, null, null, new ExportedApplication("com.example",
            null, null, null, null, false), List.of(), null, null, null);
        final ExportedModel after = changed ? new ExportedModel("b", 1, null, null, before.application(),
            List.of(new ExportedType("com.example.A", "CLASS", null, null, null, null)), null, null, null) : before;
        return new ModelDiffService().compare(before, after);
    }

    private CompareModelsUseCase compareModels(final Map<DiffCondition, Integer> met) {
        return command -> {
            models.add(command);
            return new ModelDiffResult(diff(true), new Document(DiffOutput.REPORT_FILE, "# report\n"),
                new Document(DiffOutput.EXPORT_FILE, "{}"), command.output().writesFiles()
                    ? List.of(command.output().directory().resolve(DiffOutput.REPORT_FILE)) : List.of(), met);
        };
    }

    private CompareWorkspaceUseCase compareWorkspace() {
        return command -> {
            workspaces.add(command);
            return new WorkspaceDiff("ws", "1111111", WorkspaceDiff.WORKING_COPY, List.of(
                new ApplicationDiff("order-service", ApplicationDiff.State.COMPARED, null, diff(true)),
                new ApplicationDiff("billing", ApplicationDiff.State.COMPARED, null, diff(false)),
                new ApplicationDiff("shipping", ApplicationDiff.State.ADDED, null, null),
                new ApplicationDiff("old", ApplicationDiff.State.REMOVED, null, null),
                new ApplicationDiff("stock", ApplicationDiff.State.NOT_COMPARABLE, ApplicationDiff.MISSING_IN_TO,
                    null)), new SystemDiff("a", "b", null, null, null), null,
                new Document(DiffOutput.REPORT_FILE, "# workspace\n"), new Document(DiffOutput.EXPORT_FILE, "{}"),
                List.of(), Map.of());
        };
    }

    @Test
    @DisplayName("compares two files and a directory with the defaults and ends with 0")
    void shouldCompareExportsWithDefaults() {
        final int exit = run(Map.of(), "diff", "before.json", temp.toString());

        assertThat(exit).isEqualTo(DiffCommand.COMPARED);
        assertThat(models).singleElement().satisfies(command -> {
            assertThat(command.from()).isEqualTo(new ModelSource.FileSource(Path.of("before.json")));
            assertThat(command.to()).isInstanceOf(ModelSource.DirectorySource.class);
            assertThat(command.conditions()).isEmpty();
            assertThat(command.output()).isEqualTo(new DiffOutput(Path.of("dddlens-diff"), false, "en", 60_000));
        });
        assertThat(out.toString()).contains("com.example  1 change").contains("wrote dddlens-diff/architecture-diff.md");
    }

    @Test
    @DisplayName("passes output, language, length and conditions and ends with 1 if a condition is met")
    void shouldPassOptionsAndFailOnCondition() {
        final Map<DiffCondition, Integer> met = new EnumMap<>(DiffCondition.class);
        met.put(DiffCondition.NEW_UNASSIGNED, 1);

        final int exit = run(met, "diff", "a.json", "b.json", "--output", "out", "--language", "DE", "--max-length",
            "0", "--fail-on", "new-unassigned,role-changed", "--fail-on", "any");

        assertThat(exit).isEqualTo(DiffCommand.CONDITION_MET);
        assertThat(models).singleElement().satisfies(command -> {
            assertThat(command.conditions()).containsExactly(DiffCondition.NEW_UNASSIGNED, DiffCondition.ROLE_CHANGED,
                DiffCondition.ANY);
            assertThat(command.output()).isEqualTo(new DiffOutput(Path.of("out"), false, "de", 0));
        });
        assertThat(out.toString()).contains("failed conditions: new-unassigned (1)");
    }

    @Test
    @DisplayName("writes only the report to the standard output with --stdout")
    void shouldWriteReportToStandardOutput() {
        final Map<DiffCondition, Integer> met = new EnumMap<>(DiffCondition.class);
        met.put(DiffCondition.ANY, 1);

        final int exit = run(met, "diff", "a.json", "b.json", "--stdout");

        assertThat(exit).isEqualTo(DiffCommand.CONDITION_MET);
        assertThat(out.toString()).isEqualTo("# report\n");
        assertThat(err.toString()).contains("failed conditions: any (1)");
        assertThat(models.getFirst().output().toStandardOutput()).isTrue();
    }

    @Test
    @DisplayName("compares two git states of a workspace with a selection and lists the applications")
    void shouldCompareWorkspace() {
        final int exit = run(Map.of(), "diff", "--workspace", "docs/ws.yaml", "--from", "main", "--to", "HEAD",
            "order-service", "billing");

        assertThat(exit).isZero();
        assertThat(workspaces).singleElement().satisfies(command -> {
            assertThat(command.workspaceFile()).isEqualTo(Path.of("docs/ws.yaml").toAbsolutePath().normalize());
            assertThat(command.fromRef()).isEqualTo("main");
            assertThat(command.toRef()).isEqualTo("HEAD");
            assertThat(command.applications()).containsExactly("order-service", "billing");
        });
        assertThat(out.toString()).contains("order-service  1 change", "billing        no change",
            "shipping       added", "old            removed", "stock          not comparable (missing-in-to)",
            "system         no change");
    }

    @Test
    @DisplayName("ends with 2 for invalid arguments, unknown conditions and languages and failed reading")
    void shouldRejectInvalidInput() {
        assertThat(run(Map.of(), "diff", "only-one.json")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("expected two exports");
        assertThat(run(Map.of(), "diff", "a", "b", "--fail-on", "nonsense")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("unknown condition 'nonsense'; allowed: new-unassigned");
        assertThat(run(Map.of(), "diff", "a", "b", "--language", "fr")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(run(Map.of(), "diff", "a", "b", "--max-length", "-1")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(run(Map.of(), "diff", "--workspace", "ws.yaml")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("--workspace needs --from");
        assertThat(run(Map.of(), "diff", "a", "b", "--from", "main")).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(models).isEmpty();
        final int failing = DddlensCommand.execute(new String[] {"diff", "a", "b"}, new PrintWriter(out, true),
            new PrintWriter(err, true), () -> null, () -> command -> {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Model export not found: a");
            }, this::compareWorkspace);
        assertThat(failing).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("DDDLENS-008 Model export not found: a");
    }

    @Test
    @DisplayName("compares two states of the code with --code, the same commit without comparison")
    void shouldCompareCodeStates() {
        final List<CompareCodeStatesCommand> commands = new ArrayList<>();
        final String from = "a".repeat(40);
        final String to = "b".repeat(40);
        final ModelDiffResult result = new ModelDiffResult(diff(false), new Document(DiffOutput.REPORT_FILE, "r\n"),
            new Document(DiffOutput.EXPORT_FILE, "{}"), List.of(Path.of("out/architecture-diff.md")), Map.of());
        final String[] args = {"diff", "--workspace", "ws.yaml", "--code", "shop", "--from", "main", "--to", "feature",
            "--source", "sources"};

        final int exit = DddlensCommand.execute(args, new PrintWriter(out, true), new PrintWriter(err, true),
            () -> null, () -> compareModels(Map.of()), this::compareWorkspace, () -> null, () -> command -> {
                commands.add(command);
                return new CodeStatesDiff("shop", command.from(), command.to(),
                    new AnalysedState(from, Path.of("a"), Path.of("a"), false),
                    new AnalysedState(to, Path.of("b"), Path.of("b"), false), result);
            }, () -> null);

        assertThat(exit).isEqualTo(DiffCommand.COMPARED);
        assertThat(out.toString()).contains("shop  main (" + from.substring(0, 12) + ") -> feature ("
            + to.substring(0, 12) + ")  no change");
        assertThat(commands).singleElement().satisfies(command -> {
            assertThat(command.application()).isEqualTo("shop");
            assertThat(command.options().source()).isEqualTo(SourceSelection.SOURCES);
        });
        assertThat(DddlensCommand.execute(new String[] {"diff", "--code", "shop", "--from", "main"},
            new PrintWriter(out, true), new PrintWriter(err, true), () -> null, () -> null, () -> null, () -> null,
            () -> null, () -> null)).isEqualTo(DiffCommand.INVALID_INPUT);
        assertThat(err.toString()).contains("--code needs --workspace and --from");
        assertThat(run(Map.of(), "diff", "a", "b", "--no-build")).isEqualTo(DiffCommand.INVALID_INPUT);
    }

    private int run(final Map<DiffCondition, Integer> met, final String... args) {
        return DddlensCommand.execute(args, new PrintWriter(out, true), new PrintWriter(err, true), () -> null,
            () -> compareModels(met), this::compareWorkspace);
    }
}
