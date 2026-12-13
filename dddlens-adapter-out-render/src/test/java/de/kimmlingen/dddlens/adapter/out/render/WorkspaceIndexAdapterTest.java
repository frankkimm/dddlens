package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.FailureStage;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("WorkspaceIndexAdapter")
class WorkspaceIndexAdapterTest {

    private final WorkspaceIndexAdapter adapter = new WorkspaceIndexAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("lists every application with its outcome and relative links, the same for the same result")
    void shouldWriteEntryPage() throws IOException {
        final WorkspaceResult result = result(dir);

        final Path page = adapter.write(dir, workspace(dir, "order", "shipping", "billing", "broken"), result);
        final String first = Files.readString(page, StandardCharsets.UTF_8);
        adapter.write(dir, workspace(dir, "order", "shipping", "billing", "broken"), result);

        assertThat(page).isEqualTo(dir.resolve("index.html"));
        assertThat(Files.readString(page, StandardCharsets.UTF_8)).isEqualTo(first);
        assertThat(first).isEqualTo(golden());
    }

    @Test
    @DisplayName("lists applications not selected for the run as not run, with the outputs a previous run left")
    void shouldListApplicationsNotRun() throws IOException {
        Files.createDirectories(dir.resolve("invoice"));
        Files.writeString(dir.resolve("invoice/index.html"), "");
        Files.writeString(dir.resolve("invoice/summary.md"), "");
        final ApplicationResult order = new ApplicationResult("order", dir.resolve("order"), null,
            dir.resolve("order/index.html"), dir.resolve("order/report.md"), null, null, 42, 0, 0);

        final Path page = adapter.write(dir, workspace(dir, "invoice", "order", "customer"),
            new WorkspaceResult(dir.resolve("dddlens-workspace.yaml"), List.of(order), null));

        assertThat(Files.readString(page, StandardCharsets.UTF_8))
            .containsSubsequence(
                "<tr><td>invoice</td><td>not run in this run</td><td><a href=\"invoice/index.html\">diagrams</a>"
                    + "<a href=\"invoice/summary.md\">report</a></td></tr>",
                "<tr><td>order</td><td>successful</td>",
                "<tr><td>customer</td><td>not run in this run</td><td></td></tr>");
    }

    @Test
    @DisplayName("links the report of an application not run, not its architecture page in Markdown")
    void shouldLinkReportNotArchitecturePage() throws IOException {
        Files.createDirectories(dir.resolve("invoice"));
        Files.writeString(dir.resolve("invoice/index.html"), "");
        Files.writeString(dir.resolve("invoice/README.md"), "");
        Files.writeString(dir.resolve("invoice/assignments.md"), "");
        Files.writeString(dir.resolve("invoice/assignments.html"), "");

        final Path page = adapter.write(dir, workspace(dir, "invoice"),
            new WorkspaceResult(dir.resolve("dddlens-workspace.yaml"), List.of(), null));

        assertThat(Files.readString(page, StandardCharsets.UTF_8))
            .contains("<a href=\"invoice/assignments.html\">report</a>").doesNotContain("README.md");
    }

    @Test
    @DisplayName("links the pages with the images of applications and of the system, also those of earlier runs, "
        + "and prefers the pages for the browser")
    void shouldLinkThePagesWithImages() throws IOException {
        Files.createDirectories(dir.resolve("invoice"));
        Files.writeString(dir.resolve("invoice/diagramme.md"), "");
        Files.writeString(dir.resolve("invoice/summary.md"), "");
        Files.createDirectories(dir.resolve("system"));
        Files.writeString(dir.resolve("system/diagrams.md"), "");
        Files.createDirectories(dir.resolve("order"));
        Files.writeString(dir.resolve("order/report.html"), "");
        final ApplicationResult order = new ApplicationResult("order", dir.resolve("order"), null,
            dir.resolve("order/index.html"), dir.resolve("order/report.md"), null, null, 42, 0, 0,
            dir.resolve("order/diagrams.md"));

        final Path page = adapter.write(dir, workspace(dir, "invoice", "order"), new WorkspaceResult(
            dir.resolve("dddlens-workspace.yaml"), List.of(order), null, new SystemResult(dir.resolve("system"),
                dir.resolve("system/system.html"), 0, 0, null, false)));

        assertThat(Files.readString(page, StandardCharsets.UTF_8)).contains(
            "<a href=\"system/system.html\">system overview</a> <a href=\"system/diagrams.md\">images</a></p>",
            "<td><a href=\"invoice/diagramme.md\">images</a><a href=\"invoice/summary.md\">report</a></td>",
            "<a href=\"order/index.html\">diagrams</a><a href=\"order/report.html\">report</a>");
    }

    @Test
    @DisplayName("links the section on operations of the report when the system has trees of resources")
    void shouldLinkOperations() throws IOException {
        Files.createDirectories(dir.resolve("system"));
        Files.writeString(dir.resolve("system/deployment-test-order.html"), "");

        final Path page = adapter.write(dir, workspace(dir, "order"), new WorkspaceResult(
            dir.resolve("dddlens-workspace.yaml"), List.of(), null, new SystemResult(dir.resolve("system"),
                dir.resolve("system/system.html"), 0, 0, null, false)));

        assertThat(Files.readString(page, StandardCharsets.UTF_8))
            .contains("<a href=\"system/system.html#deployment\">operations</a></p>");
    }

    @Test
    @DisplayName("reports a page that cannot be written")
    void shouldReportUnwritablePage() throws IOException {
        final Path blocker = Files.writeString(dir.resolve("file"), "");

        assertThatThrownBy(() -> adapter.write(blocker.resolve("sub"), workspace(blocker.resolve("sub"), "order"),
            result(blocker.resolve("sub"))))
            .isInstanceOf(DddlensException.class).hasMessageContaining("DDDLENS-003");
    }

    @Test
    @DisplayName("keeps the rows of the others and the system line of an earlier page in a run of selected ones")
    void shouldKeepTheEarlierPageInARunOfSelectedApplications() throws IOException {
        Files.createDirectories(dir.resolve("system"));
        final Workspace workspace = workspace(dir, "order", "shipping", "billing", "broken");
        final WorkspaceResult full = result(dir);
        final Path page = adapter.write(dir, workspace, new WorkspaceResult(full.workspaceFile(),
            full.applications(), null, new SystemResult(dir.resolve("system"), dir.resolve("system/system.html"), 0,
                0, null, false)));
        final String before = Files.readString(page, StandardCharsets.UTF_8);
        final ApplicationResult order = full.applications().getFirst();

        adapter.write(dir, workspace, new WorkspaceResult(full.workspaceFile(), List.of(order), null,
            SystemResult.skippedForSelection()));

        assertThat(Files.readString(page, StandardCharsets.UTF_8)).isEqualTo(before)
            .contains("with findings – 3 warning(s)", "system overview").doesNotContain("not run in this run");
    }

    @Test
    @DisplayName("leaves a page alone that holds the same text with other line endings")
    void shouldNotRewriteAnUnchangedPage() throws IOException {
        final Workspace workspace = workspace(dir, "order", "shipping", "billing", "broken");
        final Path page = adapter.write(dir, workspace, result(dir));
        final String crlf = Files.readString(page, StandardCharsets.UTF_8).replace("\n", "\r\n");
        Files.writeString(page, crlf, StandardCharsets.UTF_8);

        adapter.write(dir, workspace, result(dir));

        assertThat(Files.readString(page, StandardCharsets.UTF_8)).isEqualTo(crlf);
        assertThat(TextFiles.write(page, "other\n")).isTrue();
        assertThat(TextFiles.write(page, "other\r\n")).isFalse();
    }

    private static Workspace workspace(final Path dir, final String... names) {
        return new Workspace(dir.resolve("dddlens-workspace.yaml"), Arrays.stream(names)
            .map(name -> new Application(name, "1", List.of(ArtifactCoordinate.parse("g:" + name)), null,
                dir.resolve(name + "/dddlens.yaml"), new OutputLocation(dir.resolve(name), false), null, false))
            .toList());
    }

    private static WorkspaceResult result(final Path dir) {
        final ApplicationResult order = new ApplicationResult("order", dir.resolve("order"), null,
            dir.resolve("order/index.html"), dir.resolve("order/report.md"), null, null, 42, 0, 0);
        final ApplicationResult shipping = new ApplicationResult("shipping", dir.resolve("docs/shipping"), null,
            dir.resolve("docs/shipping/index.html"), dir.resolve("docs/shipping/report.md"), null, null, 38, 0, 3);
        final ApplicationResult billing = new ApplicationResult("billing", dir.resolve("billing"),
            new ApplicationFailure(FailureStage.BUILD, "exit code 1 of <mvn install>", List.of("[ERROR] x")), null,
            null, dir.resolve("billing/build.log"), Duration.ofSeconds(31), 0, 0, 0);
        final ApplicationResult broken = new ApplicationResult("broken", dir.resolve("broken"),
            ApplicationFailure.of(FailureStage.FINDINGS, "1 error finding(s)"), dir.resolve("broken/index.html"),
            dir.resolve("broken/report.md"), null, null, 2, 1, 0);
        return new WorkspaceResult(dir.resolve("dddlens-workspace.yaml"), List.of(order, shipping, billing, broken),
            null);
    }

    private static String golden() throws IOException {
        try (InputStream in = WorkspaceIndexAdapterTest.class.getResourceAsStream("/workspace/index.html")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
