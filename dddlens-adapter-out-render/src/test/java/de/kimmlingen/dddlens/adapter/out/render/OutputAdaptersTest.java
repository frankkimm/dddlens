package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Report and file output")
class OutputAdaptersTest {

    @TempDir
    private Path directory;

    @Test
    @DisplayName("renders the report under the file name of the naming scheme, in the language of the output")
    void shouldNameAndTranslateReport() {
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null,
            new TreeSet<>(List.of(Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE,
                TypeRef.of("com.example.Order"), "com.example.Order"))), null);

        final Document english = new ReportAdapter().report(model, environment("en", null, null));
        final Document german = new ReportAdapter().report(model, environment("de", DiagramNaming.LEGACY_DE, null));
        final Document named = new ReportAdapter().report(model, environment("en", null, "roles.md"));

        assertThat(english.fileName()).isEqualTo("report.md");
        assertThat(english.content()).contains("DDDLENS-103 com.example.Order has no role.");
        assertThat(german.fileName()).isEqualTo("rollenbericht.md");
        assertThat(german.content()).contains("DDDLENS-103").doesNotContain("has no role");
        assertThat(named.fileName()).isEqualTo("roles.md");
    }

    @Test
    @DisplayName("writes diagrams, overview page and all documents and returns the files sorted")
    void shouldWriteDiagramsAndDocuments() throws IOException {
        final Diagram diagram = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()), "[Order]", "@startuml\n@enduml", null);

        final List<Path> files = new FileOutputAdapter().write(directory, List.of(diagram),
            List.of(new Document("report.md", "report\r\ntext"), new Document("model.json", "{}\n")), Set.of(),
            environment("en", null, null));

        assertThat(files).isSorted().extracting(file -> directory.relativize(file).toString().replace('\\', '/'))
            .containsExactlyInAnyOrder("domain/overview.nomnoml", "domain/overview.puml", "domain/overview.html",
                "index.html", "report.md", "report.html", "model.json", "assets/graphre-0.1.3.js",
                "assets/graphre-LICENSE.txt", "assets/nomnoml-1.7.0.js", "assets/nomnoml-LICENSE.txt");
        assertThat(Files.readString(directory.resolve("report.md"), StandardCharsets.UTF_8))
            .isEqualTo("report\ntext\n");
        assertThat(Files.readString(directory.resolve("report.html"), StandardCharsets.UTF_8))
            .contains("<p><a href=\"index.html\">Overview of all diagrams</a></p>", "<p>report\ntext</p>");
        assertThat(Files.readString(directory.resolve("model.json"), StandardCharsets.UTF_8)).isEqualTo("{}\n");
    }

    @Test
    @DisplayName("legt die Skripte der Diagrammseiten neben die Ausgaben und lädt nichts aus dem Netz")
    void shouldLoadTheScriptsFromNextToTheOutputs() throws IOException {
        final Diagram diagram = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()), "[Order]", "@startuml\n@enduml", null);

        new FileOutputAdapter().write(directory, List.of(diagram), List.of(), Set.of(), environment("en", null, null));

        final String page = Files.readString(directory.resolve("domain/overview.html"), StandardCharsets.UTF_8);
        assertThat(page).contains("<script src=\"../assets/graphre-0.1.3.js\"></script>",
            "<script src=\"../assets/nomnoml-1.7.0.js\"></script>").doesNotContain("https://", "http://");
        assertThat(Files.readString(directory.resolve("assets/nomnoml-1.7.0.js"), StandardCharsets.UTF_8))
            .contains("renderSvg");
        assertThat(Files.readString(directory.resolve("assets/graphre-LICENSE.txt"), StandardCharsets.UTF_8))
            .contains("Permission is hereby granted");
    }

    @Test
    @DisplayName("schreibt ohne HTML-Seiten keine Skripte")
    void shouldWriteNoScriptsWithoutPages() throws IOException {
        final Diagram diagram = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()), "[Order]", "@startuml\n@enduml", null);

        final var output = new DddlensConfiguration.OutputConfig(null, List.of("plantuml"), "en", null, null, null,
            null, null);
        new FileOutputAdapter().writeDiagrams(directory, List.of(diagram), new RenderingEnvironment(
            new DddlensConfiguration(1, "com.example", null, null, null, null, null, null, null, output),
            new AnalysisInput(null, null), Path.of("enhanced")));

        assertThat(directory.resolve("assets")).doesNotExist();
    }

    @Test
    @DisplayName("links the page with the images from the overview page only when the page is written")
    void shouldLinkThePageWithImages() throws IOException {
        final Diagram diagram = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()), "[Order]", "@startuml\n@enduml", null);

        new FileOutputAdapter().write(directory, List.of(diagram), List.of(new Document("diagrams.md", "page")),
            Set.of(), environment("de", null, null));
        final String linked = Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8);
        new FileOutputAdapter().write(directory, List.of(diagram), List.of(), Set.of(), environment("de", null,
            null));

        assertThat(linked).contains("<p><a href=\"diagrams.md\">Alle Diagramme als Bilder auf einer Seite</a></p>");
        assertThat(Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8))
            .doesNotContain("diagrams.md");
    }

    @Test
    @DisplayName("removes obsolete files of an earlier run and ignores missing ones")
    void shouldRemoveObsoleteFiles() throws IOException {
        Files.writeString(directory.resolve("model.json"), "old");

        final List<Path> files = new FileOutputAdapter().write(directory, List.of(),
            List.of(new Document("report.md", "report")), Set.of("model.json", "modell.json"),
            environment("en", null, null));

        assertThat(directory.resolve("model.json")).doesNotExist();
        assertThat(files).containsExactly(directory.resolve("report.html"), directory.resolve("report.md"));
    }

    @Test
    @DisplayName("leaves the folder of the analysis untouched when removing obsolete files")
    void shouldKeepTheAnalysisFolder() throws IOException {
        final Path analysis = Files.createDirectories(directory.resolve("analysis"));
        Files.writeString(analysis.resolve("analysis-report.md"), "report");
        Files.writeString(analysis.resolve("dddlens.proposed.yaml"), "version: 1");

        new FileOutputAdapter().write(directory, List.of(), List.of(new Document("report.md", "report")),
            Set.of("model.json", "diagrams.md"), environment("en", null, null));

        assertThat(analysis.resolve("analysis-report.md")).hasContent("report");
        assertThat(analysis.resolve("dddlens.proposed.yaml")).hasContent("version: 1");
    }

    @Test
    @DisplayName("keeps the overview with the images and links the image of a diagram without drawing page")
    void shouldKeepTheOverviewWithImages() throws IOException {
        final Diagram sequence = new Diagram(new DiagramSpec("sequence-place", DiagramKind.SEQUENCE, "Sequence place",
            List.of()), "", "@startuml\n@enduml", null);
        final List<Document> images = List.of(new Document("sequences/sequence-place.plantuml.svg", "<svg/>"));

        new FileOutputAdapter().write(directory, List.of(sequence), images, Set.of(), environment("en", null, null));
        final String listed = Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8);
        new FileOutputAdapter().write(directory, List.of(sequence), List.of(new Document("index.html", "images")),
            Set.of(), environment("en", null, null));

        assertThat(listed).contains("<a href=\"sequences/sequence-place.plantuml.svg\">Sequence place</a>");
        assertThat(Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8)).isEqualTo("images\n");
    }

    @Test
    @DisplayName("writes the overview that lists the diagrams again with further links, as the first run listed them")
    void shouldWriteTheOverviewAgainWithLinks() throws IOException {
        final Diagram diagram = new Diagram(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()), "[Order]", "@startuml\n@enduml", null);
        new FileOutputAdapter().write(directory, List.of(diagram), List.of(new Document("diagrams.md", "page")),
            Set.of(), environment("en", null, null));
        final String first = Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8);
        final List<DiagramText> texts = List.of(new DiagramText("overview", "Overview", "Domain model", "domain",
            "[Order]", "@startuml\n@enduml"), new DiagramText("sequence-Order", "Sequence Order", "Sequences",
            "sequences", "", "@startuml\n@enduml"));

        final List<Path> files = new FileOutputAdapter().writeOverview(directory, texts,
            Map.of("System overview", "../system/index.html"), environment("en", null, null));

        assertThat(files).containsExactly(directory.resolve("index.html"));
        final String again = Files.readString(directory.resolve("index.html"), StandardCharsets.UTF_8);
        assertThat(again).contains("<p><a href=\"../system/index.html\">System overview</a></p>",
            "<a href=\"domain/overview.html\">Overview</a>", "<a href=\"sequences/sequence-Order.puml\">",
            "<a href=\"diagrams.md\">");
        assertThat(first).doesNotContain("system/index.html");
    }

    @Test
    @DisplayName("writes no overview again without diagrams or without HTML")
    void shouldWriteNoOverviewWithoutDiagrams() {
        assertThat(new FileOutputAdapter().writeOverview(directory, List.of(), Map.of("System", "s.html"),
            environment("en", null, null))).isEmpty();
    }

    private static RenderingEnvironment environment(final String language, final String fileNames,
            final String reportName) {
        final var output = new DddlensConfiguration.OutputConfig(null, null, language, null, fileNames, null, null,
            reportName);
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            null, null, output), new AnalysisInput(null, null), Path.of("enhanced"));
    }
}
