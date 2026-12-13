package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.HtmlPages.WorkspaceRow;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspaceIndexPort;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationResult;
import de.kimmlingen.dddlens.domain.workspace.SystemResult;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Writes {@code index.html} next to the workspace file: one row per application of the workspace file with its
 * outcome and links to its diagram page and report, or to the build log of a failed build. A run of selected
 * applications keeps the rows of the others and the line on the system overview from the page of an earlier run, so
 * that the page only changes where the run changed something; without an earlier page they are shown as not run,
 * with links to the outputs a previous run left. Above the table a line shows
 * the outcome of the system overview with a link to its report. The page has no time stamp, so
 * the same result gives the same file.
 */
public class WorkspaceIndexAdapter implements WorkspaceIndexPort {

    /** File name of the entry page. */
    public static final String FILE_NAME = "index.html";

    /** Result shown for an application that was not selected for the run. */
    static final String NOT_RUN = "not run in this run";

    /** Default names of the page with the images of the diagrams, in English and in the legacy German naming. */
    private static final List<String> PAGE_NAMES = List.of("diagrams.md", "diagramme.md");

    /**
     * {@inheritDoc}.
     */
    @Override
    public Path write(final Path directory, final Workspace workspace, final WorkspaceResult result) {
        final Path page = directory.resolve(FILE_NAME);
        // A run of selected applications keeps what the page of an earlier run says about the others and the system.
        final Earlier earlier = result.system() != null && result.system().skipped() ? Earlier.read(page)
            : Earlier.NONE;
        final Map<String, ApplicationResult> run = new LinkedHashMap<>();
        result.applications().forEach(application -> run.put(application.name(), application));
        final List<String> rows = new ArrayList<>();
        for (final Application application : workspace.applications()) {
            final ApplicationResult outcome = run.remove(application.name());
            rows.add(outcome != null ? HtmlPages.workspaceRow(row(directory, outcome))
                : earlier.rows().getOrDefault(HtmlPages.escapeHtml(application.name()),
                    HtmlPages.workspaceRow(notRun(directory, application))));
        }
        run.values().forEach(outcome -> rows.add(HtmlPages.workspaceRow(row(directory, outcome))));
        final String title = "dddlens workspace " + result.workspaceFile().getFileName();
        final String system = earlier.system() != null ? earlier.system()
            : system(directory, result.system(), workspace.system().page().name());
        try {
            Files.createDirectories(directory);
            TextFiles.write(page, HtmlPages.workspaceLines(title, system, rows));
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + page, e);
        }
        return page;
    }

    /**
     * Paragraph on the system overview above the table: its outcome and links to its report and to the page with its
     * images; empty if the run made no overview.
     */
    private static String system(final Path directory, final SystemResult system, final String pageName) {
        if (system == null) {
            return "";
        }
        final String outcome = system.describe();
        final String link = system.report() == null ? ""
            : " <a href=\"" + HtmlPages.escapeHtml(link(directory, html(system.report()))) + "\">system overview</a>";
        // The entry page of the system shows its images in the browser; the Markdown page only without it.
        final Optional<Path> browserPage = system.output() == null ? Optional.empty()
            : Optional.of(system.output().resolve(FILE_NAME)).filter(Files::isRegularFile);
        final Path overview = system.report() == null ? null : html(system.report());
        final String images = system.output() == null ? ""
            : browserPage.or(() -> Optional.of(system.output().resolve(pageName)).filter(Files::isRegularFile))
                .filter(page -> !page.equals(overview))
                .map(page -> " <a href=\"" + HtmlPages.escapeHtml(link(directory, page)) + "\">images</a>")
                .orElse("");
        // with deliveries, the section on operations of the report
        final String operations = system.report() == null || system.output() == null || !deliveries(system.output())
            ? "" : " <a href=\"" + HtmlPages.escapeHtml(link(directory, html(system.report()))) + "#deployment\">"
                + "operations</a>";
        return "<p>System: " + HtmlPages.escapeHtml(outcome) + link + images + operations + "</p>\n";
    }

    /** Whether the system output holds a tree of resources. */
    private static boolean deliveries(final Path output) {
        try (var files = Files.list(output)) {
            return files.anyMatch(file -> file.getFileName().toString().startsWith("deployment-"));
        } catch (final IOException e) {
            return false;
        }
    }

    private static WorkspaceRow row(final Path directory, final ApplicationResult application) {
        final List<Map.Entry<String, String>> links = new ArrayList<>();
        if (application.index() != null) {
            links.add(Map.entry(link(directory, application.index()), "diagrams"));
        }
        // The browser page shows the images itself; the Markdown page with them only stands in without it.
        if (application.images() != null && application.index() == null) {
            links.add(Map.entry(link(directory, application.images()), "images"));
        }
        if (application.report() != null) {
            links.add(Map.entry(link(directory, html(application.report())), "report"));
        }
        if (application.failed() && application.buildLog() != null) {
            links.add(Map.entry(link(directory, application.buildLog()), "build log"));
        }
        return new WorkspaceRow(application.name(), outcome(application), application.failed(), links);
    }

    /**
     * Row of an application that was not selected for this run: links to the diagram page and the report a previous
     * run left in its output directory, if they are there.
     */
    private static WorkspaceRow notRun(final Path directory, final Application application) {
        final Path output = application.output().directory();
        final List<Map.Entry<String, String>> links = new ArrayList<>();
        final boolean browserPage = Files.isRegularFile(output.resolve(FILE_NAME));
        if (browserPage) {
            links.add(Map.entry(link(directory, output.resolve(FILE_NAME)), "diagrams"));
        } else {
            imagesPage(output).ifPresent(page -> links.add(Map.entry(link(directory, page), "images")));
        }
        report(output).ifPresent(report -> links.add(Map.entry(link(directory, html(report)), "report")));
        return new WorkspaceRow(application.name(), NOT_RUN, false, links);
    }

    /**
     * The report of a previous run: a Markdown file in the output directory, whose name follows the language and the
     * configuration. The report is written with its browser form next to it, the architecture page in Markdown (for
     * example {@code README.md}) is not, so a Markdown file with an HTML file of the same name comes first.
     */
    private static Optional<Path> report(final Path output) {
        if (!Files.isDirectory(output)) {
            return Optional.empty();
        }
        try (Stream<Path> files = Files.list(output)) {
            return files.filter(file -> file.getFileName().toString().endsWith(".md") && Files.isRegularFile(file)
                && !PAGE_NAMES.contains(file.getFileName().toString()))
                .sorted(Comparator.comparing((Path file) -> html(file).equals(file)).thenComparing(Path::toString))
                .findFirst();
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * The page with the images of the diagrams a previous run left; found under its default names only.
     */
    private static Optional<Path> imagesPage(final Path output) {
        return PAGE_NAMES.stream().map(output::resolve).filter(Files::isRegularFile).findFirst();
    }

    private static String outcome(final ApplicationResult application) {
        return switch (application.outcome()) {
            case SUCCESSFUL -> "successful";
            case WITH_FINDINGS -> "with findings – " + application.warningCount() + " warning(s)";
            case FAILED -> "failed – " + application.failure().stage().name().toLowerCase(Locale.ROOT)
                + ": " + application.failure().message();
        };
    }

    /**
     * The HTML form of a Markdown page written next to it, for a link opened in the browser; the page itself without
     * one.
     */
    private static Path html(final Path page) {
        final String name = page.getFileName().toString();
        if (!name.endsWith(".md")) {
            return page;
        }
        final Path html = page.resolveSibling(name.substring(0, name.length() - ".md".length()) + ".html");
        return Files.isRegularFile(html) ? html : page;
    }

    private static String link(final Path directory, final Path target) {
        try {
            return directory.relativize(target).toString().replace('\\', '/');
        } catch (final IllegalArgumentException e) {
            return target.toUri().toString();
        }
    }

    /**
     * What the entry page of an earlier run says: its paragraph on the system overview and its row per application,
     * as this adapter wrote them.
     *
     * @param system the paragraph with its line break; {@code null} if the page has none
     * @param rows   the rows by the name of the application as written in the page
     */
    record Earlier(String system, Map<String, String> rows) {

        /** No earlier page. */
        static final Earlier NONE = new Earlier(null, Map.of());

        /**
         * Copies the rows.
         *
         * @param system paragraph or {@code null}
         * @param rows   rows; required
         */
        Earlier {
            rows = Map.copyOf(rows);
        }

        /**
         * Reads the page of an earlier run.
         *
         * @param page the entry page
         * @return what it says; {@link #NONE} if there is none or it cannot be read
         */
        static Earlier read(final Path page) {
            if (!Files.isRegularFile(page)) {
                return NONE;
            }
            try {
                String system = null;
                final Map<String, String> rows = new LinkedHashMap<>();
                for (final String line : Files.readAllLines(page, StandardCharsets.UTF_8)) {
                    if (line.startsWith("<p>System: ")) {
                        system = line + "\n";
                    } else if (line.startsWith("<tr><td>") && line.indexOf("</td>") > 0) {
                        rows.put(line.substring("<tr><td>".length(), line.indexOf("</td>")), line);
                    }
                }
                return new Earlier(system, rows);
            } catch (final IOException | RuntimeException e) {
                return NONE;
            }
        }
    }
}
