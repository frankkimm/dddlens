package de.kimmlingen.dddlens.domain.documentation;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Page model")
class PageModelTest {

    private static final PageHeader HEADER = new PageHeader("order-service", "1.0.0", "5f3e9a1", "0.1.0");

    @Test
    @DisplayName("leaves out empty tables and empty sections")
    void shouldLeaveOutEmptyContent() {
        assertThat(Block.Table.of(List.of(Text.of(TextKey.COL_TYPE)), List.of())).isEmpty();
        assertThat(Section.of(SectionId.DOMAIN, List.of(), List.of())).isEmpty();
        assertThat(Section.sub("aggregate-order", Text.literal("Order"), List.of(), List.of())).isEmpty();
        assertThat(Section.of(SectionId.DOMAIN, List.of(new Block.Paragraph(Text.literal("x"))), List.of()))
            .get().extracting(Section::anchor).isEqualTo("domain");
        assertThatThrownBy(() -> new Block.Table(List.of(Text.of(TextKey.COL_TYPE)), List.of(List.of(Cell.of("a"),
            Cell.of("b"))))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Block.BulletList(List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("gives stable anchors, independent of the language, and refuses one used twice")
    void shouldGiveStableAndUniqueAnchors() {
        assertThat(SectionId.USE_CASES.anchor()).isEqualTo("use-cases");
        assertThat(SectionId.PORTS_AND_ADAPTERS.anchor()).isEqualTo("ports-and-adapters");
        assertThat(SectionId.SYSTEM_FINDINGS.anchor()).isEqualTo("findings");
        assertThat(SectionId.ofAnchor("use-cases")).contains(SectionId.USE_CASES);
        assertThat(SectionId.ofAnchor("nonsense")).isEmpty();
        assertThat(Section.anchorOf("aggregate", "OrderLine")).isEqualTo("aggregate-orderline");
        assertThat(Section.anchorOf("interface", "com.example.OrdersApi")).isEqualTo("interface-com-example-ordersapi");
        assertThat(Section.anchorOf("part", "--")).isEqualTo("part-x");

        final Section order = Section.sub("aggregate-order", Text.literal("Order"),
            List.of(new Block.Paragraph(Text.literal("x"))), List.of()).orElseThrow();
        final Section domain = Section.of(SectionId.DOMAIN, List.of(), List.of(order)).orElseThrow();
        final Page page = new Page("order-service", Text.of(TextKey.PAGE_APPLICATION, "order-service"), HEADER,
            List.of(domain));
        assertThat(page.contents()).containsExactly(SectionId.DOMAIN);
        assertThatThrownBy(() -> new Page("order-service", Text.literal("x"), HEADER, List.of(domain, domain)))
            .hasMessageContaining("domain");
        assertThatThrownBy(() -> new Page("order service", Text.literal("x"), HEADER, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Section(null, "Bad Anchor", Text.literal("x"), null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("knows texts with either a key or a literal, and cells as code or with a link")
    void shouldBuildTextsAndCells() {
        assertThat(Text.of(TextKey.PAGE_APPLICATION, "billing").arguments()).containsExactly("billing");
        assertThatThrownBy(() -> new Text(TextKey.UNKNOWN, null, "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Text(null, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Cell.code(null)).isEqualTo(Cell.of(""));
        assertThat(Cell.code("Order").linked("#aggregate-order")).extracting(Cell::code, Cell::link)
            .containsExactly(true, "#aggregate-order");
        assertThat(Cell.of(TextKey.UNKNOWN).text().key()).isEqualTo(TextKey.UNKNOWN);
        assertThat(HEADER.source()).isEqualTo("order-service 1.0.0 (5f3e9a1)");
        assertThat(new PageHeader("shop", null, null, null).source()).isEqualTo("shop");
        for (final SectionId id : SectionId.values()) {
            assertThat(id.title()).as("heading of " + id).isNotNull();
        }
    }

    @Test
    @DisplayName("applies the defaults of the settings and refuses invalid values")
    void shouldApplyTheDefaultsOfTheSettings() {
        final DocumentationSettings off = DocumentationSettings.off();
        assertThat(off.enabled()).isFalse();
        assertThat(off.format()).isEqualTo(DocumentationFormat.MARKDOWN);
        assertThat(off.directory()).isEqualTo(Path.of("docs-generated"));
        assertThat(off.headingLevel()).isEqualTo(1);
        assertThat(off.sections()).isEqualTo(EnumSet.allOf(SectionId.class));
        assertThat(off.indexName()).isEqualTo("index");
        assertThat(off.embed()).isEqualTo(EmbedMode.AUTO);
        assertThat(off.languageOr("de")).isEqualTo("de");
        assertThat(off.languageOr(null)).isEqualTo("en");
        assertThat(DocumentationSettings.on().enabled()).isTrue();
        assertThat(DocumentationFormat.ASCIIDOC.extension()).isEqualTo("adoc");

        final DocumentationSettings some = new DocumentationSettings(true, DocumentationFormat.ASCIIDOC,
            Path.of("out"), "en", 2, Set.of(SectionId.DOMAIN), "start", EmbedMode.LINK);
        assertThat(some.shows(SectionId.DOMAIN)).isTrue();
        assertThat(some.shows(SectionId.FINDINGS)).isFalse();
        assertThat(some.languageOr("de")).isEqualTo("en");
        assertThatThrownBy(() -> new DocumentationSettings(true, null, null, "fr", 0, null, null, null))
            .hasMessageContaining("fr");
        assertThatThrownBy(() -> new DocumentationSettings(true, null, null, null, 5, null, null, null))
            .hasMessageContaining("5");
    }
}
