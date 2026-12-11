package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.QuickRunOutputs;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A correction from the web UI: options of a type, preview, saving exactly one entry into the configuration and the
 * quick run whose model the views show afterwards.
 */
@DisplayName("Correcting a type")
class CorrectAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Path WORK = Path.of("target/acceptance/correct").toAbsolutePath();

    private static final String PAYMENTS = "com.example.orders.application.Payments";

    private static final String PAYMENTS_ENTRY = "  - { class: application.Payments, role: SECONDARY_PORT }\n";

    private final DddlensRunner runner = new DddlensRunner();

    private Path config;
    private Path workspace;

    @BeforeEach
    void prepare() throws IOException {
        delete(WORK);
        Files.createDirectories(WORK);
        config = WORK.resolve("dddlens.yaml");
        final String example = Files.readString(EXAMPLES.resolve("order-spring/dddlens.yaml"), StandardCharsets.UTF_8)
            .replace("\r\n", "\n");
        assertThat(example).contains(PAYMENTS_ENTRY);
        Files.writeString(config, example.replace(PAYMENTS_ENTRY, ""), StandardCharsets.UTF_8);
        workspace = WORK.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: order
                version: 1.0.0
                directory: %s
                source: sources
                config: dddlens.yaml
                output: out/order
            """.formatted(EXAMPLES.resolve("order-spring").toString().replace('\\', '/')), StandardCharsets.UTF_8);
        delete(QuickRunOutputs.directory(workspace, "order"));
        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null,
            null), null));
        runner.openWorkspace().execute(workspace);
    }

    @Test
    @DisplayName("saves exactly the new entry, runs quickly and shows the type with its role")
    void shouldCorrectAType() throws IOException {
        final String before = Files.readString(config, StandardCharsets.UTF_8);
        final View.FixOptions options = runner.loadFixOptions().execute("order", PAYMENTS);
        assertThat(options.roles()).isEmpty();
        assertThat(options.entry()).isFalse();
        assertThat(options.choices()).contains("SECONDARY_PORT", "AGGREGATE_ROOT");

        final CorrectionCommand assign = command(CorrectionCommand.Kind.ASSIGN_ROLE, List.of("SECONDARY_PORT"),
            null);
        final CorrectionResult preview = runner.previewCorrection().execute(assign);
        assertThat(preview.rejection()).isNull();
        assertThat(preview.excerpt()).filteredOn(line -> !"CONTEXT".equals(line.kind()))
            .extracting(CorrectionResult.ExcerptLine::text)
            .containsExactly(PAYMENTS_ENTRY.stripTrailing());
        assertThat(Files.readString(config, StandardCharsets.UTF_8)).isEqualTo(before);

        final CorrectionResult saved = runner.correctAssignment().execute(command(CorrectionCommand.Kind.ASSIGN_ROLE,
            List.of("SECONDARY_PORT"), options.fingerprint()));

        assertThat(saved.saved()).isTrue();
        assertThat(added(before, Files.readString(config, StandardCharsets.UTF_8)))
            .containsExactly(PAYMENTS_ENTRY.stripTrailing());

        final QuickRunUseCase.Result run = runner.quickRun().execute(new QuickRunUseCase.Command(workspace, "order"));
        assertThat(run.successful()).as(run.message()).isTrue();
        final View.Type type = (View.Type) runner.loadView().execute(new ViewQuery.Type("order", PAYMENTS));
        assertThat(type.roles()).extracting(View.RoleRow::role).containsExactly("SECONDARY_PORT");
        assertThat(type.roles().getFirst().sourceKind()).isEqualTo("YAML_CLASS");
        final View.Application application = (View.Application) runner.loadView()
            .execute(new ViewQuery.Application("order"));
        assertThat(application.card().quick()).isTrue();
        assertThat(WORK.resolve("out/order")).isDirectoryNotContaining("glob:**/*.yaml");
    }

    @Test
    @DisplayName("rejects an aggregate without identity and does not write over a file changed outside")
    void shouldRejectAndProtect() throws IOException {
        final View.FixOptions options = runner.loadFixOptions().execute("order", PAYMENTS);

        final CorrectionResult rejected = runner.previewCorrection().execute(command(
            CorrectionCommand.Kind.ASSIGN_ROLE, List.of("AGGREGATE_ROOT"), null));
        assertThat(rejected.rejection()).isEqualTo("MISSING_IDENTITY");
        assertThat(rejected.excerpt()).isEmpty();

        Files.writeString(config, Files.readString(config, StandardCharsets.UTF_8) + "# edited outside\n",
            StandardCharsets.UTF_8);
        assertThatThrownBy(() -> runner.correctAssignment().execute(command(CorrectionCommand.Kind.EXCLUDE,
            List.of(), options.fingerprint())))
            .isInstanceOfSatisfying(DddlensException.class,
                e -> assertThat(e.code()).isEqualTo(DddlensException.FILE_CHANGED));
        assertThat(Files.readString(config, StandardCharsets.UTF_8)).doesNotContain("role: IGNORE");
    }

    private static CorrectionCommand command(final CorrectionCommand.Kind kind, final List<String> roles,
            final String fingerprint) {
        return new CorrectionCommand("order", kind, PAYMENTS, roles, Map.of(), null, fingerprint, false);
    }

    /** The lines of the new text that the old one does not have, in order; fails if a line was removed. */
    private static List<String> added(final String before, final String after) {
        final List<String> old = new ArrayList<>(before.lines().toList());
        final List<String> added = new ArrayList<>();
        for (final String line : after.lines().toList()) {
            if (!old.isEmpty() && old.getFirst().equals(line)) {
                old.removeFirst();
            } else {
                added.add(line);
            }
        }
        assertThat(old).as("lines removed").isEmpty();
        return added;
    }

    private static void delete(final Path directory) throws IOException {
        if (Files.exists(directory)) {
            try (Stream<Path> paths = Files.walk(directory)) {
                for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }
}
