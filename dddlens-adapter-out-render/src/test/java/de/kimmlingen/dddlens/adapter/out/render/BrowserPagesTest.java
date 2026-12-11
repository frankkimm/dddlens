package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Pages for the browser")
class BrowserPagesTest {

    private static final PageTexts TEXTS = new PageTexts("en", "missing",
        "Rendering", "interactive (nomnoml)", Map.of("Role report", "report.html"));

    @TempDir
    private Path dir;

    @Test
    @DisplayName("show every image, the PlantUML image first and switchable to the nomnoml image")
    void shouldShowTheImagesWithASwitch() {
        final Document page = new HtmlImagesPageAdapter().page("index.html", "Shop – diagrams", "shop 1.0", TEXTS,
            List.of(new PageEntry("Domain", "Overview", "domain/overview.plantuml.svg", "domain/overview.puml",
                "PlantUML", "domain/overview.svg", "nomnoml", "domain/overview.html"),
                new PageEntry("Sequences", "Sequence place", "sequences/sequence-place.plantuml.svg",
                    "sequences/sequence-place.puml", "PlantUML"),
                new PageEntry("Sequences", "Sequence cancel", null, null, "PlantUML")));

        assertThat(page.fileName()).isEqualTo("index.html");
        assertThat(page.content()).contains("<title>Shop – diagrams</title>", "<p>shop 1.0</p>",
            "<a href=\"report.html\">Role report</a>",
            "Rendering: <label><input type=\"radio\" name=\"rendering\" value=\"default\" checked> PlantUML</label>",
            "value=\"alternative\"> nomnoml</label>",
            "<img src=\"domain/overview.plantuml.svg\" alt=\"Overview\" data-default=\"domain/overview.plantuml.svg\""
                + " data-alternative=\"domain/overview.svg\">",
            "<a href=\"domain/overview.puml\">PlantUML</a> · <a href=\"domain/overview.html\">interactive (nomnoml)</a>",
            "<img src=\"sequences/sequence-place.plantuml.svg\" alt=\"Sequence place\">",
            "<h3 id=\"sequence-cancel\">Sequence cancel</h3>\n<div class=\"figure\">\n<p>missing</p>",
            "<li><a href=\"#domain\">Domain</a>", "data-' + choice.value");
    }

    @Test
    @DisplayName("show no switch when no diagram has an image of the other text form")
    void shouldShowNoSwitchWithoutAlternative() {
        final Document page = new HtmlImagesPageAdapter().page("index.html", "T", "", TEXTS, List.of(
            new PageEntry("Domain", "Overview", "domain/overview.plantuml.svg", null, "PlantUML")));

        assertThat(page.content()).doesNotContain("type=\"radio\"", "data-alternative=");
    }

    @Test
    @DisplayName("turn the Markdown of the report into HTML with headings, aligned tables, lists and inline code")
    void shouldTurnTheReportIntoHtml() {
        final String html = MarkdownHtml.page("""
            # Role report

            ## Summary

            | Role | Count |
            |---|---:|
            | `a.B` | 2 |
            | x \\| y | **3** |

            ### Area

            - Aggregate: `Order` → `Line`
            - see [overview](index.html)

            Some <text>.
            """, "en", "Overview of all diagrams");

        assertThat(html).contains("<title>Role report</title>", "<h1>Role report</h1>",
            "<p><a href=\"index.html\">Overview of all diagrams</a></p>", "<h2>Summary</h2>",
            "<tr><th>Role</th><th style=\"text-align: right\">Count</th></tr>",
            "<tr><td><code>a.B</code></td><td style=\"text-align: right\">2</td></tr>",
            "<tr><td>x | y</td><td style=\"text-align: right\"><strong>3</strong></td></tr>", "<h3>Area</h3>",
            "<li>Aggregate: <code>Order</code> → <code>Line</code></li>",
            "<li>see <a href=\"index.html\">overview</a></li>", "<p>Some &lt;text&gt;.</p>");
        assertThat(html).doesNotContain("<h1>Role report</h1>\n<h1>", "|---");
    }

    @Test
    @DisplayName("show the rendered images of the system in the report, PlantUML first")
    void shouldShowTheSystemImagesInTheReport() throws IOException {
        final Path output = dir.resolve("system");
        Files.createDirectories(output);
        for (final String name : List.of("system-components.plantuml.svg", "system-components.svg",
            "system-components.puml", "system-components.html", "system-context-map.plantuml.svg")) {
            Files.writeString(output.resolve(name), "<svg/>", StandardCharsets.UTF_8);
        }

        final Path report = new SystemReportAdapter().write(SystemOutputAdaptersTest.system(),
            new SystemSettings(output, false, "de", false));

        assertThat(Files.readString(report, StandardCharsets.UTF_8)).contains(
            "Darstellung: <label><input type=\"radio\" name=\"rendering\" value=\"default\" checked> PlantUML",
            "<img src=\"system-components.plantuml.svg\" alt=\"System – Komponenten\""
                + " data-default=\"system-components.plantuml.svg\" data-alternative=\"system-components.svg\">",
            "<a href=\"system-components.puml\">PlantUML</a> · <a href=\"system-components.html\">interaktiv"
                + " (nomnoml)</a>",
            "<img src=\"system-context-map.plantuml.svg\" alt=\"System – Context Map\">");
    }

    @Test
    @DisplayName("link the pages drawing the system diagrams when no image was rendered")
    void shouldLinkTheSystemDiagramsWithoutImages() throws IOException {
        final Path report = new SystemReportAdapter().write(SystemOutputAdaptersTest.system(),
            new SystemSettings(dir.resolve("system"), false, "en", false));

        assertThat(Files.readString(report, StandardCharsets.UTF_8)).contains("href=\"system-components.html\"")
            .doesNotContain("<img");
    }
}
