package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.correction.port.in.QuickRunUseCase;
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
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Setting the access of a port method to a table from the use case view of the web UI, on the example
 * {@code order-adapters}: the methods through which a use case reaches a table, preview, saving into the configuration
 * and the quick run whose view marks the table as set.
 */
@DisplayName("Setting the access of a table from the web UI")
class AccessCorrectionAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Path WORK = Path.of("target/acceptance/access-correction").toAbsolutePath();

    private static final String FIND = "com.example.shop.application.port.in.FindOrderUseCase";

    private static final String PLACE = "com.example.shop.application.port.in.PlaceOrderUseCase";

    private final DddlensRunner runner = new DddlensRunner();

    private Path config;
    private Path workspace;

    @BeforeEach
    void prepare() throws IOException {
        delete(WORK);
        Files.createDirectories(WORK);
        config = WORK.resolve("dddlens.yaml");
        Files.copy(EXAMPLES.resolve("order-adapters/dddlens.yaml"), config);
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
            """.formatted(EXAMPLES.resolve("order-adapters").toString().replace('\\', '/')), StandardCharsets.UTF_8);
        delete(QuickRunOutputs.directory(workspace, "order"));
        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null,
            null), null));
        runner.openWorkspace().execute(workspace);
    }

    @Test
    @DisplayName("lists the methods of a table, writes an exception where the method reaches more tables and runs")
    void shouldSetTheAccessOfATable() throws IOException {
        final String before = Files.readString(config, StandardCharsets.UTF_8);
        final View.AccessOptions options = runner.loadAccessOptions().execute("order", PLACE, "orders");
        assertThat(options.methods()).isNotEmpty();
        final View.AccessMethod save = options.methods().stream().filter(method -> method.name().equals("save"))
            .findFirst().orElseThrow();
        assertThat(save.method()).isEqualTo("com.example.shop.application.port.out.OrderRepository.save");
        assertThat(save.derived()).isEqualTo("WRITE");
        assertThat(save.configured()).isNull();
        assertThat(save.tables()).contains("orders", "order_line");
        assertThat(save.target()).isEqualTo("TABLE");

        final AccessCommand none = new AccessCommand("order", PLACE, save.method(), "orders", "none", null);
        final CorrectionResult preview = runner.previewAccess().execute(none);
        assertThat(preview.rejection()).isNull();
        assertThat(preview.excerpt()).filteredOn(line -> "ADDED".equals(line.kind()))
            .extracting(CorrectionResult.ExcerptLine::text)
            .contains("      - { method: " + save.method() + ", tables: { orders: none } }");
        assertThat(Files.readString(config, StandardCharsets.UTF_8)).isEqualTo(before);

        final CorrectionResult saved = runner.setAccess().execute(new AccessCommand("order", PLACE, save.method(),
            "orders", "none", options.fingerprint()));
        assertThat(saved.saved()).isTrue();
        assertThat(Files.readString(config, StandardCharsets.UTF_8))
            .contains("    access:\n      - { method: " + save.method() + ", tables: { orders: none } }\n");

        final View.AccessOptions after = runner.loadAccessOptions().execute("order", PLACE, "orders");
        final View.AccessMethod set = after.methods().stream().filter(method -> method.name().equals("save"))
            .findFirst().orElseThrow();
        assertThat(set.configured()).isEqualTo("none");
        assertThat(set.scope()).isEqualTo("TABLE");

        final CorrectionResult removed = runner.setAccess().execute(new AccessCommand("order", PLACE, save.method(),
            "orders", null, after.fingerprint()));
        assertThat(removed.saved()).isTrue();
        assertThat(Files.readString(config, StandardCharsets.UTF_8)).contains("    access: []\n");
    }

    @Test
    @DisplayName("marks the table as set in the view after the quick run and rejects a method that does not reach it")
    void shouldShowTheSetAccess() {
        final View.AccessOptions options = runner.loadAccessOptions().execute("order", FIND, "orders");
        final View.AccessMethod method = options.methods().getFirst();
        assertThat(method.derived()).isEqualTo("READ");

        final CorrectionResult saved = runner.setAccess().execute(new AccessCommand("order", FIND, method.method(),
            "orders", "write", options.fingerprint()));
        assertThat(saved.saved()).isTrue();
        final QuickRunUseCase.Result run = runner.quickRun().execute(new QuickRunUseCase.Command(workspace, "order"));
        assertThat(run.successful()).as(run.message()).isTrue();

        final View.UseCase view = (View.UseCase) runner.loadView().execute(new ViewQuery.UseCase("order", FIND));
        final View.Box orders = view.columns().stream().filter(column -> column.key().equals("TARGETS"))
            .flatMap(column -> column.boxes().stream()).filter(box -> box.label().equals("orders")).findFirst()
            .orElseThrow();
        assertThat(orders.note()).isEqualTo("WRITE");
        assertThat(orders.configured()).isTrue();

        final CorrectionResult rejected = runner.previewAccess().execute(new AccessCommand("order", FIND,
            "com.example.shop.application.port.out.OrderRepository.delete", "orders", "write", null));
        assertThat(rejected.rejection()).isEqualTo("ACCESS_NOT_REACHED");
        assertThat(rejected.field()).isEqualTo("method");
    }

    private static void delete(final Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (final Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                path.toFile().setWritable(true);
                Files.delete(path);
            }
        }
    }
}
