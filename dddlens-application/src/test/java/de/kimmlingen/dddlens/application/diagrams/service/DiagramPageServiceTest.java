package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.DiagramText;
import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiagramPageService")
class DiagramPageServiceTest {

    private static final DiagramText OVERVIEW = new DiagramText("overview", "Overview", "Domain model", "domain",
        "[A]", "@startuml\n@enduml\n");

    private static final DiagramText SEQUENCE = new DiagramText("sequence-place", "Sequence place",
        "Sequence diagrams", "sequences", "", "@startuml\n@enduml\n");

    private static final List<String> ALL = List.of("nomnoml", "plantuml", "html", "svg");

    private final List<List<PageEntry>> pages = new ArrayList<>();

    private final DiagramPageService service = new DiagramPageService((fileName, title, subtitle, missing,
        entries) -> {
        pages.add(entries);
        return new Document(fileName, title + "|" + subtitle + "|" + missing);
    });

    @Test
    @DisplayName("shows the PlantUML images by default with links to the written texts")
    void shouldShowPlantUmlImages() {
        final Optional<Document> page = service.page(List.of(OVERVIEW, SEQUENCE), ALL, PageSettings.defaults(),
            Set.of("domain/overview.plantuml.svg", "sequences/sequence-place.plantuml.svg"), "Shop – diagrams",
            "shop 1.0", Labels.of("en"));

        assertThat(page).hasValueSatisfying(document -> assertThat(document.content()).isEqualTo(
            "Shop – diagrams|shop 1.0|The image could not be rendered (see the report)."));
        assertThat(pages.getFirst()).containsExactly(
            new PageEntry("Domain model", "Overview", "domain/overview.plantuml.svg", "domain/overview.puml",
                "PlantUML"),
            new PageEntry("Sequence diagrams", "Sequence place", "sequences/sequence-place.plantuml.svg",
                "sequences/sequence-place.puml", "PlantUML"));
    }

    @Test
    @DisplayName("shows the nomnoml images when chosen, sequences still from PlantUML")
    void shouldShowNomnomlImages() {
        service.page(List.of(OVERVIEW, SEQUENCE), List.of("plantuml", "svg"), new PageSettings(true,
            ImageSource.NOMNOML, null), Set.of("domain/overview.svg"), "T", "", Labels.of("de"));

        assertThat(pages.getFirst()).containsExactly(
            new PageEntry("Domain model", "Overview", "domain/overview.svg", null, "nomnoml"),
            new PageEntry("Sequence diagrams", "Sequence place", null, "sequences/sequence-place.puml", "PlantUML"));
    }

    @Test
    @DisplayName("writes no page when it is switched off, without images or without diagrams; by default with images")
    void shouldWriteNoPage() {
        assertThat(service.page(List.of(OVERVIEW), ALL, PageSettings.disabled(), Set.of(), "T", "", Labels.of("en")))
            .isEmpty();
        assertThat(service.page(List.of(OVERVIEW), List.of("nomnoml", "plantuml", "html"), PageSettings.defaults(),
            Set.of(), "T", "", Labels.of("en"))).isEmpty();
        // without formats the default holds svg: the page is written
        assertThat(service.page(List.of(OVERVIEW), null, PageSettings.defaults(), Set.of(), "T", "",
            Labels.of("en"))).isPresent();
        pages.clear();
        assertThat(service.page(List.of(), ALL, PageSettings.defaults(), Set.of(), "T", "", Labels.of("en")))
            .isEmpty();
        assertThat(pages).isEmpty();
    }

    @Test
    @DisplayName("puts the overview for the browser together with both images, the texts and the drawing pages")
    void shouldPutTheOverviewForTheBrowserTogether() {
        final List<PageTexts> texts = new ArrayList<>();
        final DiagramPageService browser = new DiagramPageService((fileName, title, subtitle, missing, entries) ->
            new Document(fileName, ""), (fileName, title, subtitle, pageTexts, entries) -> {
                pages.add(entries);
                texts.add(pageTexts);
                return new Document(fileName, title);
            });

        final Optional<Document> page = browser.indexPage(List.of(OVERVIEW, SEQUENCE), ALL, PageSettings.defaults(),
            Set.of("domain/overview.plantuml.svg", "domain/overview.svg", "sequences/sequence-place.plantuml.svg"),
            "Shop – diagrams", "shop 1.0", Map.of("Role report", "report.html"), Labels.of("de"));

        assertThat(page).hasValueSatisfying(document -> assertThat(document.fileName()).isEqualTo("index.html"));
        assertThat(pages.getFirst()).containsExactly(
            new PageEntry("Domain model", "Overview", "domain/overview.plantuml.svg", "domain/overview.puml",
                "PlantUML", "domain/overview.svg", "nomnoml", "domain/overview.html"),
            new PageEntry("Sequence diagrams", "Sequence place", "sequences/sequence-place.plantuml.svg",
                "sequences/sequence-place.puml", "PlantUML"));
        assertThat(texts.getFirst()).isEqualTo(new PageTexts("de",
            "Das Bild konnte nicht erzeugt werden (siehe Bericht).", "Darstellung", "interaktiv (nomnoml)",
            Map.of("Role report", "report.html")));
        assertThat(browser.indexPage(List.of(OVERVIEW), List.of("plantuml", "svg"), PageSettings.defaults(),
            Set.of(), "T", "", Map.of(), Labels.of("en"))).isEmpty();
        assertThat(service.indexPage(List.of(OVERVIEW), ALL, PageSettings.defaults(), Set.of(), "T", "", Map.of(),
            Labels.of("en"))).isEmpty();
    }

    @Test
    @DisplayName("uses the German sentence for a missing image")
    void shouldUseTheLanguageOfTheOutput() {
        final Optional<Document> page = service.page(List.of(OVERVIEW), ALL, PageSettings.defaults(), Set.of(), "T",
            "", Labels.of("de"));

        assertThat(page.orElseThrow().content()).endsWith("|Das Bild konnte nicht erzeugt werden (siehe Bericht).");
    }
}
