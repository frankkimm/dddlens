package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.adapter.out.output.export.json.ModelExportReaderAdapter;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.port.in.AnalyzeApplicationCommand;
import de.kimmlingen.dddlens.application.diagrams.model.RendererCoordinates;
import de.kimmlingen.dddlens.application.diagrams.port.in.GenerationResult;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.process.MessageLink;
import de.kimmlingen.dddlens.domain.process.ProcessFacts;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * BPMN processes at the examples {@code process-*}: models among the resources, workers of the Java client and of the
 * Spring SDK, patterns of the configuration, collaborations and messages.
 */
@DisplayName("BPMN processes")
class ProcessesAcceptanceTest {

    private static final Path EXAMPLES = Path.of(System.getProperty("examples.dir", "../dddlens-examples"));

    @Test
    @DisplayName("binds the steps to the workers of the annotations and reports the step without code")
    void shouldBindAnnotatedWorkers() {
        final BuildModelResult result = Examples.buildModel("process-annotation");

        assertThat(bindings(result)).containsExactlyInAnyOrder(
            "shipping Task_pick ShippingWorkers.pick shipping.pick LITERAL",
            "shipping Task_pack ShippingWorkers.pack pack METHOD");
        assertThat(result.model().processes().entry("shipping").orElseThrow().deployed()).isTrue();
        assertThat(result.model().processes().bindings()).isNotEmpty()
            .allSatisfy(binding -> assertThat(binding.performer().line()).as("line of %s", binding).isPositive());
        assertThat(findings(result)).contains("DDDLENS-140 Shipping Notify customer shipping.notify",
            "DDDLENS-141 ShippingWorkers.handover shipping.handover");
    }

    @Test
    @DisplayName("binds a worker per implementation of the step interface, through a foreign helper, and reports the rest")
    void shouldBindRegisteredWorkers() {
        final BuildModelResult result = Examples.buildModel("process-client");

        assertThat(bindings(result)).containsExactlyInAnyOrder(
            "invoicing Task_check CheckInvoiceStep.type invoice.check METHOD",
            "invoicing Task_book BookInvoiceStep.type invoice.book METHOD",
            "invoicing Task_approve InvoiceWorkers.open invoice.assign LITERAL",
            "invoicing Task_check InvoiceWorkers.checkAgain Task_check LITERAL",
            "invoicing Task_archive ArchiveWorkers.open invoice.archive LITERAL");
        assertThat(result.model().processes().code().openPerformers()).singleElement().satisfies(open -> {
            assertThat(open.type().qualifiedName()).endsWith("ArchiveWorkers");
            assertThat(open.file()).isEqualTo("com/example/invoicing/adapter/in/process/ArchiveWorkers.java");
            assertThat(open.line()).isPositive();
            assertThat(open.reason()).contains("com.example.toolkit.Workers.open");
        });
        assertThat(findings(result)).contains("DDDLENS-145 Invoicing INVOICE_UNPAID",
            "DDDLENS-146 InvoiceWorkers INVOICE_DUPLICATE", "DDDLENS-147 InvoiceWorkers.review Task_review",
            "DDDLENS-148 Invoicing limit").doesNotContain("DDDLENS-145 Invoicing INVOICE_REJECTED");
    }

    @Test
    @DisplayName("proposes a worker pattern for the open performers in the analysis, as comment")
    void shouldProposeWorkersInTheAnalysis() throws IOException {
        final Path output = Examples.output("analysis-processes/process-client");
        Files.deleteIfExists(output.resolve("dddlens.yaml"));

        new DddlensRunner().analyzeApplication().execute(new AnalyzeApplicationCommand(new AnalysisInput(List.of(
            Examples.classes("process-client")), Examples.classpath()).withApplication("process-client", "1.0.0"),
            output.resolve("dddlens.yaml"), output.resolve("analysis"), AnalysisOptions.DEFAULT));

        assertThat(output.resolve("dddlens.yaml")).content().contains("# processes:",
            "#     - registeredBy: com.example.invoicing.adapter.in.process.ArchiveWorkers",
            "applications[].processes");
    }

    @Test
    @DisplayName("binds the steps through the patterns of the configuration and names the unused pattern")
    void shouldBindByPatterns() {
        final BuildModelResult result = Examples.buildModel("process-pattern");

        assertThat(bindings(result)).contains("billing Task_collect CollectTask. billing-collect PATTERN",
            "billing Task_remind RemindTask. billing-remind PATTERN");
        assertThat(result.model().processes().entry("billing").orElseThrow().deployed()).isTrue();
        assertThat(findings(result)).contains("DDDLENS-152 billing.retired.*.type workers",
            "DDDLENS-142 ArchiveTask a registration the configuration has no value for billing.tasks.archive.type",
            "DDDLENS-148 Billing paid").noneMatch(text -> text.startsWith("DDDLENS-142 BillingSetup"));
    }

    @Test
    @DisplayName("reads pools, message flows and timers and reports the missing called process")
    void shouldReadTheCollaboration() {
        final BuildModelResult result = Examples.buildModel("process-collaboration");

        final ProcessFacts facts = result.model().processes();
        assertThat(facts.models()).singleElement().satisfies(model -> {
            assertThat(model.participants()).hasSize(2);
            assertThat(model.messageFlows()).hasSize(3);
        });
        assertThat(findings(result)).contains("DDDLENS-143 Ordering Collect payment payment").noneMatch(text -> text.startsWith("DDDLENS-144"));
    }

    @Test
    @DisplayName("reports the message no code sends and binds the receipt")
    void shouldReadTheMessages() {
        final BuildModelResult result = Examples.buildModel("process-messages");

        assertThat(bindings(result)).containsExactly("payment Task_receipt PaymentListener.open payment.receipt LITERAL");
        assertThat(findings(result)).contains("DDDLENS-144 Payment payment.refunded")
            .noneMatch(text -> text.equals("DDDLENS-144 Payment payment.received"));
        assertThat(result.model().processes().messages()).singleElement().satisfies(link -> {
            assertThat(link.message()).isEqualTo("payment.received");
            assertThat(link.channel()).isEqualTo("payments.received");
            assertThat(link.basis()).isEqualTo(MessageLink.Basis.CONFIGURATION);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"process-collaboration", "process-client", "process-messages"})
    @DisplayName("writes the processes into the report")
    void shouldReportTheProcesses(final String example) throws IOException {
        final GenerationResult result = Examples.run(example, "processes/" + example, false);

        assertThat(result.successful()).as("findings: %s", result.findings()).isTrue();
        final Path output = Examples.output("processes/" + example);
        assertThat(Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8)).contains("## Processes");
        GoldenFiles.assertMatches(output, "processes/" + example, Set.of(".md"));
        final ProcessFacts written = Examples.buildModel(example).model().processes();
        final ProcessFacts read = new ModelExportReaderAdapter().read(Files.readString(output.resolve("model.json"),
            StandardCharsets.UTF_8), example).views().processes();
        assertThat(read.entries()).extracting(ProcessFacts.ProcessEntry::key)
            .containsExactlyElementsOf(written.entries().stream().map(ProcessFacts.ProcessEntry::key).toList());
        assertThat(read.bindings()).hasSameSizeAs(written.bindings());
        assertThat(read.code().performers()).hasSameSizeAs(written.code().performers());
        assertThat(read.sends()).isEqualTo(written.sends());
        assertThat(read.called()).isEqualTo(written.called());
        assertThat(read.entries().getFirst().process().elements()).hasSameSizeAs(written.entries().getFirst()
            .process().elements());
    }

    @Test
    @Tag("slow")
    @DisplayName("draws a process with its own layout, links its elements to the architecture page and shows the image")
    void shouldDrawTheProcesses() throws IOException {
        final Path base = Examples.classes("process-annotation").getParent().getParent();
        final Path config = Examples.output("processes-image").getParent().resolve("processes-image.yaml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, withoutOutput(Files.readString(base.resolve("dddlens.yaml"),
            StandardCharsets.UTF_8)) + """

            output:
              formats: [plantuml, html, svg]
              svg:
                sources: [plantuml]
                isolation: in-process
                cache: false
            """, StandardCharsets.UTF_8);
        final ClasspathRenderers renderers = new ClasspathRenderers(Set.of());
        final GenerationResult result = new DddlensRunner(new MimaArtifactResolutionAdapter(), renderers)
            .run(new DddlensRequest(config, List.of(Examples.classes("process-annotation")), Examples.classpath(),
                Examples.output("processes-image"), false));
        final Path output = Examples.output("processes-image");

        assertThat(result.findings()).extracting(finding -> finding.category().code()).doesNotContain("DDDLENS-114");
        assertThat(renderers.provided()).extracting(RendererCoordinates::name).contains("bpmn");
        final String svg = Files.readString(output.resolve("processes/shipping.bpmn.svg"), StandardCharsets.UTF_8);
        assertThat(svg).contains("<a href=\"../architecture.html#process-shipping-task-pick\">")
            .contains("https://bpmn.io");
        assertThat(Files.readString(output.resolve("architecture.html"), StandardCharsets.UTF_8))
            .contains("<img src=\"processes/shipping.bpmn.svg\"").contains("id=\"process-shipping-task-pick\"");
    }

    @Test
    @Tag("slow")
    @DisplayName("provides no renderer for processes to an application without BPMN models")
    void shouldProvideNoRendererWithoutModels() throws IOException {
        final Path base = Examples.classes("order-adapters").getParent().getParent();
        final Path config = Examples.output("processes-none").getParent().resolve("processes-none.yaml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, withoutOutput(Files.readString(base.resolve("dddlens.yaml"),
            StandardCharsets.UTF_8)) + """

            output:
              formats: [svg]
              svg:
                sources: [nomnoml]
                isolation: in-process
            """, StandardCharsets.UTF_8);
        final ClasspathRenderers renderers = new ClasspathRenderers(Set.of());
        new DddlensRunner(new MimaArtifactResolutionAdapter(), renderers).run(new DddlensRequest(config,
            List.of(Examples.classes("order-adapters")), Examples.classpath(), Examples.output("processes-none"),
            false));

        assertThat(renderers.provided()).extracting(RendererCoordinates::name).doesNotContain("bpmn");
        assertThat(Examples.output("processes-none").resolve("processes")).doesNotExist();
    }

    @Test
    @DisplayName("shows the deployed version and the newer one from the folder of models the workspace names")
    void shouldReportTheVersionsOfAFurtherSource() throws IOException {
        final Path work = Path.of("target/acceptance/processes-workspace").toAbsolutePath();
        Files.createDirectories(work);
        final Path example = EXAMPLES.resolve("process-versions").toAbsolutePath().normalize();
        final Path workspace = work.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: returns
                directory: %s
                config: %s
                processes:
                  - %s
            """.formatted(slash(example), slash(example.resolve("dddlens.yaml")),
                slash(example.resolve("models"))), StandardCharsets.UTF_8);

        final ApplicationResult application = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null)).applications().getFirst();

        assertThat(application.failure()).as("failure").isNull();
        final String report = Files.readString(application.report(), StandardCharsets.UTF_8);
        assertThat(report).contains("## Processes", "Task_recycle");
        GoldenFiles.assertMatches(application.outputDirectory(), "processes/process-versions", Set.of(".md"));
        assertThat(application.outputDirectory().resolve("processes/returns.bpmn")).content(StandardCharsets.UTF_8)
            .contains("Task_inspect").doesNotContain("Task_recycle");
        assertThat(application.outputDirectory().resolve("processes/returns@2.bpmn")).content(StandardCharsets.UTF_8)
            .contains("Task_recycle");
        final String page = Files.readString(application.outputDirectory().resolve("architecture.html"),
            StandardCharsets.UTF_8);
        // the example has no repository with a web view: its places stay text, the page names no local folder
        assertThat(page).contains("id=\"processes\"", "id=\"process-returns-task-inspect\"")
            .doesNotContain("file:").doesNotContain(slash(example));
    }

    @Test
    @DisplayName("names no folder of the machine in the outputs, neither of the build of the sources nor of a source")
    void shouldNameNoLocalFolderInTheOutputs() throws IOException {
        final Path work = Path.of("target/acceptance/processes-local").toAbsolutePath();
        Files.createDirectories(work);
        final Path example = EXAMPLES.resolve("process-versions").toAbsolutePath().normalize();
        final Path workspace = work.resolve("dddlens-workspace.yaml");
        // compiled from the sources in a temporary folder, with models from a folder outside any repository
        Files.writeString(workspace, """
            version: 1
            applications:
              - name: returns
                directory: %s
                config: %s
                source: sources
                processes:
                  - %s
            """.formatted(slash(example), slash(example.resolve("dddlens.yaml")),
                slash(example.resolve("models"))), StandardCharsets.UTF_8);

        final ApplicationResult application = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null)).applications().getFirst();

        assertThat(application.failure()).as("failure").isNull();
        final String temporary = slash(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize());
        final List<Path> texts;
        try (Stream<Path> files = Files.walk(application.outputDirectory())) {
            texts = files.filter(Files::isRegularFile).filter(file -> file.getFileName().toString()
                .matches(".*\\.(html|md|adoc|json|puml|nomnoml|svg)")).toList();
        }
        assertThat(texts).isNotEmpty();
        for (final Path file : texts) {
            final String text = Files.readString(file, StandardCharsets.UTF_8).replace('\\', '/');
            assertThat(text).as(file.toString()).doesNotContain("file:/").doesNotContain("dddlens-sources-")
                .doesNotContain(temporary).doesNotContain(slash(example));
        }
    }

    @Test
    @DisplayName("a call of the process of another application of the workspace raises no finding and links to it")
    void shouldCallTheProcessOfAnotherApplication() throws IOException {
        final Path work = Path.of("target/acceptance/processes-calls").toAbsolutePath();
        Files.createDirectories(work);
        final Path ordering = EXAMPLES.resolve("process-collaboration").toAbsolutePath().normalize();
        final Path payments = EXAMPLES.resolve("process-messages").toAbsolutePath().normalize();
        final Path workspace = work.resolve("dddlens-workspace.yaml");
        Files.writeString(workspace, """
            version: 1
            system:
              output: out/system
            applications:
              - name: ordering
                directory: %s
                config: %s
                output: out/ordering
              - name: payments
                directory: %s
                config: %s
                output: out/payments
            """.formatted(slash(ordering), slash(ordering.resolve("dddlens.yaml")), slash(payments),
                slash(payments.resolve("dddlens.yaml"))), StandardCharsets.UTF_8);

        final List<ApplicationResult> applications = new DddlensRunner().runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, RunOptions.DEFAULT, null)).applications();

        final ApplicationResult order = applications.getFirst();
        assertThat(Files.readString(order.report(), StandardCharsets.UTF_8)).doesNotContain("DDDLENS-143");
        assertThat(order.outputDirectory().resolve("model.json")).content(StandardCharsets.UTF_8)
            .containsPattern("\"called\"\\s*:\\s*\\[\\s*\\{\\s*\"process\"\\s*:\\s*\"payment\"\\s*,\\s*\"application\""
                + "\\s*:\\s*\"payments\"");
        assertThat(order.outputDirectory().resolve("architecture.html")).content(StandardCharsets.UTF_8)
            .contains("../payments/architecture.html#process-payment");
    }

    private static String slash(final Path path) {
        return path.toString().replace('\\', '/');
    }

    private static List<String> bindings(final BuildModelResult result) {
        return result.model().processes().bindings().stream().map(binding -> binding.process() + " "
            + binding.element() + " " + simple(binding.performer().type().qualifiedName()) + "."
            + binding.performer().method() + " " + binding.performer().workType().value() + " "
            + binding.typeSource()).toList();
    }

    private static String simple(final String name) {
        return name.substring(Math.max(name.lastIndexOf('.'), name.lastIndexOf('$')) + 1);
    }

    private static List<String> findings(final BuildModelResult result) {
        return result.model().findings().stream().filter(finding -> finding.category().code().compareTo(
            "DDDLENS-140") >= 0 && finding.category().code().compareTo("DDDLENS-153") < 0).map(
                ProcessesAcceptanceTest::text).toList();
    }

    private static String text(final Finding finding) {
        return finding.category().code() + " " + String.join(" ", finding.arguments()).strip();
    }

    /** The configuration without its section output, which the test gives itself; a key may be given only once. */
    private static String withoutOutput(final String configuration) {
        return configuration.replaceAll("(?m)^output:\\R(?:[ \\t].*\\R?)*", "");
    }
}
