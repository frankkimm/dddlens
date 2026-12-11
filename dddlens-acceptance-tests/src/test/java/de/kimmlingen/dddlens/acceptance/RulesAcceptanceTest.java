package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rules and parts from the web UI: the configuration with how each rule takes effect, the preview of a new rule and
 * of a removed one, built with the role resolution of a run, and saving exactly the changed entry.
 */
@DisplayName("Changing rules and parts")
class RulesAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"))
        .toAbsolutePath().normalize();

    private static final Path WORK = Path.of("target/acceptance/rules").toAbsolutePath();

    private static final String APP = "com.example.orders.application.";

    private final DddlensRunner runner = new DddlensRunner();

    private Path config;

    @BeforeEach
    void prepare() throws IOException {
        delete(WORK);
        Files.createDirectories(WORK);
        config = WORK.resolve("dddlens.yaml");
        Files.writeString(config, Files.readString(EXAMPLES.resolve("order-spring/dddlens.yaml"),
            StandardCharsets.UTF_8).replace("\r\n", "\n"), StandardCharsets.UTF_8);
        final Path workspace = WORK.resolve("dddlens-workspace.yaml");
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
        runner.runWorkspace().execute(new RunWorkspaceCommand(workspace, null, new RunOptions(true, false, null,
            null), null));
        runner.openWorkspace().execute(workspace);
    }

    @Test
    @DisplayName("shows the rules with their hits, previews a new rule where single assignments win and saves it")
    void shouldAddARule() throws IOException {
        final View.Configuration view = runner.loadConfiguration().execute("order");
        assertThat(view.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo("values");
            assertThat(rule.hits()).isPositive();
        });
        assertThat(view.entries()).extracting(entry -> entry.type().id()).contains(APP + "OrderService");

        final RuleCommand add = new RuleCommand("order", RuleCommand.Kind.ADD_RULE, 0, new RuleCommand.Rule(
            "services", "application", "", "Service", "", List.of("APPLICATION_SERVICE"), 0, false, false), null, null,
            null, false);
        final RuleChangeResult preview = runner.previewRuleChange().execute(add);

        assertThat(preview.rejection()).isNull();
        assertThat(preview.hits()).extracting(ElementRef::id).contains(APP + "OrderService");
        assertThat(preview.notApplied()).extracting(RuleChangeResult.NotApplied::reason).containsOnly("SINGLE_ENTRY");
        assertThat(preview.excerpt()).filteredOn(line -> "ADDED".equals(line.kind()))
            .extracting(CorrectionResult.ExcerptLine::text)
            .containsExactly("  - { id: services, package: application, nameSuffix: Service, role: APPLICATION_SERVICE }");

        final String before = Files.readString(config, StandardCharsets.UTF_8);
        final RuleChangeResult saved = runner.changeRules().execute(new RuleCommand("order",
            RuleCommand.Kind.ADD_RULE, 0, add.rule(), null, null, view.fingerprint(), false));
        assertThat(saved.saved()).isTrue();
        assertThat(Files.readString(config, StandardCharsets.UTF_8)).isEqualTo(before.replace(
            "role: VALUE_OBJECT }\n", "role: VALUE_OBJECT }\n"
                + "  - { id: services, package: application, nameSuffix: Service, role: APPLICATION_SERVICE }\n"));
    }

    @Test
    @DisplayName("previews the types of a removed rule and rejects a duplicate identifier")
    void shouldRemoveARule() {
        final RuleChangeResult removed = runner.previewRuleChange().execute(new RuleCommand("order",
            RuleCommand.Kind.REMOVE_RULE, 0, null, null, null, null, false));

        // the rule matches Order and OrderId, whose single assignments win, so no role changes
        assertThat(removed.hits()).extracting(ElementRef::id)
            .containsExactly("com.example.orders.domain.Order", "com.example.orders.domain.OrderId");
        assertThat(removed.changed()).isEmpty();
        // the only rule goes, so the list becomes empty
        assertThat(removed.excerpt()).filteredOn(line -> !"CONTEXT".equals(line.kind()))
            .extracting(CorrectionResult.ExcerptLine::text).containsExactly("rules:",
                "  - { id: values, package: domain, kind: record, role: VALUE_OBJECT }", "rules: []");

        assertThat(runner.previewRuleChange().execute(new RuleCommand("order", RuleCommand.Kind.ADD_RULE, 0,
            new RuleCommand.Rule("values", "domain", "", "", "", List.of("ENTITY"), 0, false, false), null, null, null,
            false)).rejection()).isEqualTo("DUPLICATE_ID");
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
