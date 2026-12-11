package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalysisResult;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Analyses the example applications. Without configuration the analysis writes one that a normal run accepts; with
 * the hand-written configuration that file stays unchanged and the proposal agrees with it.
 */
@Tag("slow")
@DisplayName("Analysis of the examples")
class AnalysisAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    private static final Set<String> FILES = Set.of("dddlens.yaml", "analysis-report.md", "analysis.json");

    /** Agreement the analysis reaches at least with a hand-written configuration. */
    private static final double MINIMUM_AGREEMENT = 0.95;

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-yaml", "order-adapters", "order-application-only", "payment", "library-layered"})
    @DisplayName("writes a configuration that a normal run accepts without errors")
    void shouldWriteWorkingConfiguration(final String example) throws IOException {
        final Path output = Examples.output("analysis/" + example);
        final Path config = output.resolve("dddlens.yaml");
        Files.deleteIfExists(config);

        final AnalysisResult result = analyze(example, config, output.resolve("analysis"), AnalysisOptions.DEFAULT);
        final GenerationResult run = new DddlensRunner().run(new DddlensRequest(config,
            List.of(Examples.classes(example)), Examples.classpath(), output.resolve("run"), false));

        assertThat(result.configurationWritten()).isEqualTo(config);
        assertThat(result.proposalFile()).isNull();
        assertThat(result.status()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(result.selectedProfile()).isEqualTo(switch (example) {
            case "order-application-only" -> "hexagonal-application";
            case "library-layered" -> "layered";
            default -> "hexagonal";
        });
        assertThat(run.successful()).as("findings of the normal run: %s", run.findings()).isTrue();
        GoldenFiles.assertMatches(output, "analysis/" + example, FILES);
    }

    @Test
    @DisplayName("a layered application gets aggregates and entities from its persistence entities and a domain"
        + " diagram")
    void shouldAnalyseLayeredApplication() throws IOException {
        final Path output = Examples.output("analysis/library-layered");

        final AnalysisResult compared = analyze("library-layered", EXAMPLES.resolve("library-layered/dddlens.yaml"),
            Examples.output("analysis-compare/library-layered").resolve("analysis"), AnalysisOptions.DEFAULT);

        assertThat(compared.agreement()).as(report(compared)).isGreaterThanOrEqualTo(MINIMUM_AGREEMENT);
        // the file names the profile; aggregates with their identity are more than the profile gives, so they stay
        assertThat(Files.readString(output.resolve("dddlens.yaml"))).contains("\nprofile: layered\n",
            "{ class: model.Book, role: AGGREGATE_ROOT, identity: isbn }",
            "{ class: model.Copy, role: ENTITY, identity: id }");
        assertThat(output.resolve("run/domain")).isDirectoryContaining(path -> path.getFileName().toString()
            .startsWith("overview"));
    }

    @Test
    @DisplayName("a given profile wins; the report names it and the better score of the other profile")
    void shouldFollowGivenProfile() throws IOException {
        final Path output = Examples.output("analysis-forced");
        Files.deleteIfExists(output.resolve("dddlens.yaml"));

        final AnalysisResult result = analyze("library-layered", output.resolve("dddlens.yaml"),
            output.resolve("analysis"), new AnalysisOptions("hexagonal", null, null));

        assertThat(result.selectedProfile()).isEqualTo("hexagonal");
        assertThat(report(result)).contains("| Profile | hexagonal (given) |", "The profile was given by the user.")
            .containsPattern("\\| layered \\| 1\\.00 \\|");
    }

    @Test
    @DisplayName("an application without recognisable style gets a partial proposal")
    void shouldProposePartiallyWithoutStyle() throws IOException {
        final Path output = Examples.output("analysis-partial");
        final AnalysisResult result = analyzeFixture(output, new DddlensRunner(), null);

        assertThat(result.status()).isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(result.partial()).isTrue();
        assertThat(report(result)).contains("| Status | partial |", "only candidates with high confidence");
    }

    @Test
    @DisplayName("a profile that exists only in the test is used through the port, without other changes")
    void shouldUseFurtherProfile() throws IOException {
        final Path output = Examples.output("analysis-test-profile");
        final DddlensRunner runner = new DddlensRunner(new de.kimmlingen.dddlens.adapter.out.maven
            .MimaArtifactResolutionAdapter(), new ClasspathRenderers(Set.of()), List.of(new TestOnlyProfile()));

        final AnalysisResult result = analyzeFixture(output, runner, TestOnlyProfile.NAME);

        assertThat(result.selectedProfile()).isEqualTo(TestOnlyProfile.NAME);
        assertThat(Files.readString(output.resolve("dddlens.yaml"))).contains("\nprofile: test-only\n");
    }

    /**
     * Analyses the classes of a small program without architecture style, copied apart from the other test classes.
     */
    private static AnalysisResult analyzeFixture(final Path output, final DddlensRunner runner,
            final String profile) throws IOException {
        final String fixture = "de/kimmlingen/dddlens/acceptance/fixture/nostyle";
        final Path classes = output.resolve("classes");
        Files.createDirectories(classes.resolve(fixture));
        try (var files = Files.list(Path.of("target/test-classes").resolve(fixture))) {
            for (final Path file : files.toList()) {
                Files.copy(file, classes.resolve(fixture).resolve(file.getFileName().toString()),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.deleteIfExists(output.resolve("dddlens.yaml"));
        return runner.analyzeApplication().execute(new AnalyzeApplicationCommand(new AnalysisInput(List.of(classes),
            List.of()).withApplication("nostyle", "1.0.0"), output.resolve("dddlens.yaml"), output.resolve("analysis"),
            new AnalysisOptions(profile, "de.kimmlingen.dddlens.acceptance.fixture", null)));
    }

    @Test
    @DisplayName("writes byte-identical files in two runs")
    void shouldBeDeterministic() throws IOException {
        for (final String run : List.of("1", "2")) {
            final Path output = Examples.output("analysis-determinism-" + run);
            Files.deleteIfExists(output.resolve("dddlens.yaml"));
            analyze("order-adapters", output.resolve("dddlens.yaml"), output.resolve("analysis"),
                new AnalysisOptions(null, null, "de"));
        }

        GoldenFiles.assertSameContent(Examples.output("analysis-determinism-1"),
            Examples.output("analysis-determinism-2"), FILES);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"order-yaml", "order-adapters", "order-mixed", "shop-contexts", "library-layered"})
    @DisplayName("agrees with the hand-written configuration and leaves it unchanged")
    void shouldAgreeWithHandWrittenConfiguration(final String example) throws IOException {
        final Path config = EXAMPLES.resolve(example).resolve("dddlens.yaml");
        final byte[] before = Files.readAllBytes(config);
        final Path analysis = Examples.output("analysis-compare/" + example).resolve("analysis");

        final AnalysisResult result = analyze(example, config, analysis, AnalysisOptions.DEFAULT);

        assertThat(Files.readAllBytes(config)).isEqualTo(before);
        assertThat(result.configurationWritten()).isNull();
        assertThat(result.proposalFile()).isEqualTo(analysis.resolve("dddlens.proposed.yaml"));
        assertThat(analysis.resolve("dddlens.proposed.yaml")).exists();
        assertThat(result.agreement()).as(report(result)).isGreaterThanOrEqualTo(MINIMUM_AGREEMENT);
    }

    @Test
    @DisplayName("names the entries of the hand-written configuration that a convention covers")
    void shouldNameRedundantEntries() throws IOException {
        final Path config = EXAMPLES.resolve("order-yaml").resolve("dddlens.yaml");
        final Path analysis = Examples.output("analysis-redundant/order-yaml").resolve("analysis");

        final AnalysisResult result = analyze("order-yaml", config, analysis, AnalysisOptions.DEFAULT);

        assertThat(report(result)).contains("## Conventions", "### Entries that can be left out",
            "| `classes` | `domain.Order` | `profileRules:hexagonal` |", "| `rules` | `identities` |");
    }

    /**
     * Two small examples differ from the proposal in exactly one type each, where the hand-written file is the
     * weaker one: payment leaves its handler without role, the import example calls all records of its model
     * package read models, although the one in question is data fetched from a source, not a view for queries.
     */
    @ParameterizedTest(name = "{0}: {1}")
    @org.junit.jupiter.params.provider.CsvSource({
        "payment, com.example.payment.application.usecase.PayHandler",
        "order-application-only, com.example.orderimport.application.model.OrderOverview"})
    @DisplayName("differs from a small hand-written configuration in exactly the known type")
    void shouldDifferInKnownTypeOnly(final String example, final String type) throws IOException {
        final Path config = EXAMPLES.resolve(example).resolve("dddlens.yaml");
        final byte[] before = Files.readAllBytes(config);
        final Path analysis = Examples.output("analysis-compare/" + example).resolve("analysis");

        final AnalysisResult result = analyze(example, config, analysis, AnalysisOptions.DEFAULT);

        assertThat(Files.readAllBytes(config)).isEqualTo(before);
        assertThat(result.deviations()).as(report(result)).isOne();
        assertThat(Files.readString(analysis.resolve("analysis.json"))).contains("\"type\": \"" + type + "\"");
    }

    @Test
    @DisplayName("analyses a workspace from the command line: writes the missing configuration, keeps the other")
    void shouldAnalyseWorkspaceFromCommandLine() throws IOException {
        final Path folder = Examples.output("analysis-workspace");
        Files.createDirectories(folder.resolve("order-kept"));
        Files.deleteIfExists(folder.resolve("order-new/dddlens.yaml"));
        final Path kept = Files.copy(EXAMPLES.resolve("order-yaml/dddlens.yaml"), folder.resolve(
            "order-kept/dddlens.yaml"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        final byte[] before = Files.readAllBytes(kept);
        final Path workspace = Files.writeString(folder.resolve("dddlens-workspace.yaml"), """
            version: 1
            applications:
              - name: order-kept
                analysis: com.example.examples:order-yaml:1.0
              - name: order-new
                analysis: com.example.examples:order-adapters:2.0
            """, StandardCharsets.UTF_8);
        final java.io.StringWriter out = new java.io.StringWriter();
        final DddlensRunner runner = new DddlensRunner(ExampleArtifactResolution.examples());

        final int exit = de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand.execute(new String[] {"analyze",
            workspace.toString()}, new java.io.PrintWriter(out, true), new java.io.PrintWriter(out, true),
            runner::runWorkspace, runner::compareModels, runner::compareWorkspace, runner::analyzeWorkspace);

        assertThat(exit).as(out.toString()).isZero();
        assertThat(Files.readAllBytes(kept)).isEqualTo(before);
        assertThat(folder.resolve("order-kept/analysis/dddlens.proposed.yaml")).exists();
        assertThat(folder.resolve("order-new/dddlens.yaml")).content().contains("profile: hexagonal");
        assertThat(folder.resolve("order-new/analysis/analysis-report.md")).exists();
        assertThat(out.toString()).contains("[order-new] wrote order-new/dddlens.yaml",
            "[order-kept] wrote order-kept/analysis/dddlens.proposed.yaml", "Summary");
    }

    @Test
    @DisplayName("agrees with the self description of dddlens")
    void shouldAgreeWithSelfDescription() throws IOException {
        final Path root = Path.of("..");
        final List<Path> classes = SelfDescription.MODULES.stream()
            .map(module -> root.resolve(module).resolve("target/classes")).toList();
        final Path config = root.resolve("src/dddlens/dddlens.yaml");
        final byte[] before = Files.readAllBytes(config);

        final AnalysisResult result = new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(
            new AnalysisInput(classes, Examples.classpath()).withApplication("dddlens", "1.0.0"), config,
            Examples.output("analysis-compare/self").resolve("analysis"), AnalysisOptions.DEFAULT));

        assertThat(Files.readAllBytes(config)).isEqualTo(before);
        assertThat(result.selectedProfile()).isEqualTo("hexagonal-application");
        assertThat(result.agreement()).as(report(result)).isGreaterThanOrEqualTo(MINIMUM_AGREEMENT);
    }

    @Test
    @DisplayName("proposes nothing for roles from the code and counts them in the report")
    void shouldLeaveRolesFromCode() throws IOException {
        final Path output = Examples.output("analysis/order-markers");
        Files.deleteIfExists(output.resolve("dddlens.yaml"));

        final AnalysisResult result = analyze("order-markers", output.resolve("dddlens.yaml"),
            output.resolve("analysis"), AnalysisOptions.DEFAULT);

        final String report = report(result);
        assertThat(report).containsPattern("\\| with a role from the code \\| [1-9]\\d* \\|");
        assertThat(Files.readString(output.resolve("dddlens.yaml"))).doesNotContain("domain.Order,");
    }

    @Test
    @DisplayName("writes a proposal without comparison next to an invalid configuration and keeps it")
    void shouldKeepInvalidConfiguration() throws IOException {
        final Path output = Examples.output("analysis-invalid");
        Files.createDirectories(output);
        final String invalid = "version: 2\nbasePackage: x\nscope:\n  packages: [x..]\n";
        final Path config = Files.writeString(output.resolve("dddlens.yaml"), invalid);

        final AnalysisResult result = analyze("order-yaml", config, output.resolve("analysis"),
            AnalysisOptions.DEFAULT);

        assertThat(Files.readString(config)).isEqualTo(invalid);
        assertThat(result.agreement()).isNull();
        assertThat(result.existingProblem()).contains("version");
        assertThat(report(result)).contains("No comparison with the existing configuration");
    }

    @Test
    @DisplayName("rejects an unknown profile with the list of profiles")
    void shouldRejectUnknownProfile() {
        final Path output = Examples.output("analysis-unknown-profile");

        assertThatThrownBy(() -> analyze("order-yaml", output.resolve("dddlens.yaml"), output.resolve("analysis"),
            new AnalysisOptions("onion", null, null)))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT);
                assertThat(e.getMessage()).contains("hexagonal, hexagonal-application");
            });
    }

    private static AnalysisResult analyze(final String example, final Path config, final Path analysis,
            final AnalysisOptions options) {
        return new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(new AnalysisInput(
            List.of(Examples.classes(example)), Examples.classpath()).withApplication(example, "1.0.0"), config,
            analysis, options));
    }

    private static String report(final AnalysisResult result) {
        try {
            return Files.readString(result.report(), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
