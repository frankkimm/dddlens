package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.domain.output.Document;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MarkdownDiagramPageAdapter")
class MarkdownDiagramPageAdapterTest {

    private final MarkdownDiagramPageAdapter adapter = new MarkdownDiagramPageAdapter();

    @Test
    @DisplayName("writes title, versions, table of contents and one image with its source per diagram")
    void shouldWriteThePage() {
        final Document page = adapter.page("diagrams.md", "Shop – diagrams", "shop 1.0.0 · dddlens 0.1.0", "missing",
            List.of(new PageEntry("Domain", "Overview", "domain/overview.plantuml.svg", "domain/overview.puml",
                "PlantUML"), new PageEntry("Domain", "Aggregate Order", "domain/aggregate-Order.plantuml.svg", null,
                    "PlantUML"), new PageEntry("Inbound adapters", "Inbound adapter overview",
                        "adapter-in/adapter-in-overview.svg", "adapter-in/adapter-in-overview.nomnoml", "nomnoml")));

        assertThat(page.fileName()).isEqualTo("diagrams.md");
        assertThat(page.content()).isEqualTo("""
            # Shop – diagrams

            shop 1.0.0 · dddlens 0.1.0

            - [Domain](#domain)
              - [Overview](#overview)
              - [Aggregate Order](#aggregate-order)
            - [Inbound adapters](#inbound-adapters)
              - [Inbound adapter overview](#inbound-adapter-overview)

            ## Domain

            ### Overview

            [![Overview](domain/overview.plantuml.svg)](domain/overview.plantuml.svg)

            [PlantUML](domain/overview.puml)

            ### Aggregate Order

            [![Aggregate Order](domain/aggregate-Order.plantuml.svg)](domain/aggregate-Order.plantuml.svg)

            ## Inbound adapters

            ### Inbound adapter overview

            [![Inbound adapter overview](adapter-in/adapter-in-overview.svg)](adapter-in/adapter-in-overview.svg)

            [nomnoml](adapter-in/adapter-in-overview.nomnoml)
            """);
    }

    @Test
    @DisplayName("writes a sentence instead of an image that could not be rendered and still links the source")
    void shouldNameAMissingImage() {
        final Document page = adapter.page("diagrams.md", "T", "", "The image could not be rendered (see the report).",
            List.of(new PageEntry("Domain", "Overview", null, "domain/overview.puml", "PlantUML")));

        assertThat(page.content()).isEqualTo("""
            # T

            - [Domain](#domain)
              - [Overview](#overview)

            ## Domain

            ### Overview

            The image could not be rendered (see the report).

            [PlantUML](domain/overview.puml)
            """);
    }

    @Test
    @DisplayName("numbers equal titles and keeps all anchors unique, also against section headings")
    void shouldKeepTitlesAndAnchorsUnique() {
        final Document page = adapter.page("diagrams.md", "Domain model", "", "-", List.of(
            new PageEntry("Domain model", "Domain model", "a.svg", null, "nomnoml"),
            new PageEntry("Domain model", "Area [Orders]", "b.svg", null, "nomnoml"),
            new PageEntry("Domain model", "Area [Orders]", "c.svg", null, "nomnoml")));

        assertThat(page.content()).contains("- [Domain model](#domain-model-1)\n",
            "  - [Domain model](#domain-model-2)\n", "  - [Area \\[Orders\\] (1)](#area-orders-1)\n",
            "  - [Area \\[Orders\\] (2)](#area-orders-2)\n", "### Area [Orders] (2)\n");
    }

    @Test
    @DisplayName("lists diagrams without a section directly below the title")
    void shouldWriteDiagramsWithoutSection() {
        final Document page = adapter.page("diagrams.md", "System – diagrams", "dddlens 0.1.0", "-", List.of(
            new PageEntry("", "System – components", "system-components.plantuml.svg", "system-components.puml",
                "PlantUML")));

        assertThat(page.content()).contains("- [System – components](#system--components)\n",
            "\n## System – components\n", "(system-components.plantuml.svg)");
    }

    @Test
    @DisplayName("encodes the characters of a path that would end a link")
    void shouldEncodePaths() {
        final Document page = adapter.page("diagrams.md", "T", "", "-", List.of(
            new PageEntry("", "A", "my dir/a (1).svg", null, "nomnoml")));

        assertThat(page.content()).contains("(my%20dir/a%20%281%29.svg)");
    }
}
