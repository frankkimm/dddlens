package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.workspace.port.out.SystemDiagramPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemExportPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SystemReportPort;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.system.ApplicationInput;
import de.kimmlingen.dddlens.domain.system.DeclaredRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.SystemAssembler;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.SystemResult.SystemOutcome;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SystemOverviewService")
class SystemOverviewServiceTest {

    private static final Path ROOT = Path.of("").toAbsolutePath().getRoot().resolve("docs");

    private final List<String> written = new ArrayList<>();

    private final SystemDiagramPort diagrams = (system, settings) -> {
        written.add("diagrams");
        return List.of(settings.output().resolve("system-components.puml"));
    };

    private final SystemReportPort report = (system, settings) -> {
        written.add("report");
        return settings.output().resolve("index.html");
    };

    private final SystemExportPort export = (system, settings) -> {
        written.add("export");
        return settings.output().resolve("system.json");
    };

    @Test
    @DisplayName("writes diagrams, export and report and counts the findings")
    void shouldWriteOverview() {
        final Workspace workspace = workspace(new SystemSettings(ROOT.resolve("system"), false, null, false),
            List.of());

        final SystemResult result = service().create(workspace, List.of(ApplicationInput.notAnalysed("order", "x")));

        assertThat(written).containsExactly("diagrams", "export", "report");
        assertThat(result.report()).isEqualTo(ROOT.resolve("system/index.html"));
        assertThat(result.outcome()).isEqualTo(SystemOutcome.SUCCESSFUL);
    }

    @Test
    @DisplayName("names kind and place of an exception without message, so that the failure is not taken for success")
    void shouldDescribeAnExceptionWithoutMessage() {
        final NullPointerException exception = new NullPointerException();
        exception.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("de.example.SystemDiagrams", "componentsNomnoml", "SystemDiagrams.java", 180)});

        assertThat(SystemOverviewService.failure(exception))
            .isEqualTo("NullPointerException at SystemDiagrams.componentsNomnoml:180");
        assertThat(SystemOverviewService.failure(new IllegalStateException("broken"))).isEqualTo("broken");
        assertThat(SystemResult.failed(ROOT, null).failure()).isEqualTo("failed without reason");
    }

    @Test
    @DisplayName("fails with DDDLENS-007 before writing when a declaration names an unknown client")
    void shouldStopOnUnknownReference() {
        final Workspace workspace = workspace(null, List.of(
            new DeclaredRelation("order", "bank", "MissingClient", null, null, null, null)));

        final SystemResult result = service().create(workspace, List.of(ApplicationInput.analysed("order",
            new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null, null))));

        assertThat(written).isEmpty();
        assertThat(result.outcome()).isEqualTo(SystemOutcome.FAILED);
        assertThat(result.failure()).startsWith("DDDLENS-007 dddlens-workspace.yaml: relation: order has no client");
    }

    @Test
    @DisplayName("fails when an output cannot be written and counts warnings in strict mode as errors")
    void shouldReportWriteFailureAndStrictFindings() {
        final SystemReportPort broken = (system, settings) -> {
            throw new IllegalStateException("disk full");
        };
        final SystemResult failed = new SystemOverviewService(new SystemAssembler(List.of()), diagrams, broken,
            export).create(workspace(null, List.of()), List.of());
        assertThat(failed.failure()).isEqualTo("disk full");

        final SystemResult strict = service().create(workspace(new SystemSettings(ROOT.resolve("system"), true,
            "de", true), List.of(new DeclaredRelation("bank", "order", null, "Api", null, null, null))),
            List.of(ApplicationInput.notAnalysed("order", "x")));
        assertThat(strict.errorCount()).isEqualTo(1);
        assertThat(strict.outcome()).isEqualTo(SystemOutcome.FAILED);
    }

    private SystemOverviewService service() {
        return new SystemOverviewService(new SystemAssembler(List.of()), diagrams, report, export);
    }

    private static Workspace workspace(final SystemSettings settings, final List<DeclaredRelation> relations) {
        final Application order = new Application("order", "1", List.of(ArtifactCoordinate.parse("g:order")), null,
            ROOT.resolve("order/dddlens.yaml"), new OutputLocation(ROOT.resolve("order"), false), null, false);
        return new Workspace(ROOT.resolve("dddlens-workspace.yaml"), List.of(order), settings,
            List.of(new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null)), relations);
    }
}
