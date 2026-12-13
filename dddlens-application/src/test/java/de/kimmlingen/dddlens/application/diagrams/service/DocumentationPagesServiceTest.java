package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.port.out.DocumentationPagePort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageContext;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageOutputPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageWriteResult;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.documentation.DocumentationFormat;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.Page;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DocumentationPagesService")
class DocumentationPagesServiceTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private static final Path OUTPUT = Path.of("target", "out").toAbsolutePath();

    private final RecordingFormat format = new RecordingFormat();

    private final RecordingOutput output = new RecordingOutput();

    private final DocumentationPagesService service = new DocumentationPagesService(List.of(format), output);

    @Test
    @DisplayName("writes nothing when the pages are switched off")
    void shouldWriteNothingWhenOff() {
        assertThat(service.writeApplication(model(DocumentationSettings.off()), generated(), provenance(), OUTPUT))
            .isEmpty();
        assertThat(output.pages).isEmpty();
    }

    @Test
    @DisplayName("writes the page into the target folder below the output, with the diagrams relative to it")
    void shouldWriteThePageWithRelativeDiagrams() {
        output.foreign = List.of("shop.md");

        final List<Finding> findings = service.writeApplication(model(DocumentationSettings.on()), generated(),
            provenance(), OUTPUT);

        assertThat(output.directory).isEqualTo(OUTPUT.resolve("docs-generated"));
        assertThat(output.pages).extracting(Document::fileName).containsExactly("shop.md");
        assertThat(format.page.title().arguments()).containsExactly("shop");
        assertThat(format.page.header().source()).isEqualTo("shop 1.0");
        assertThat(format.context.diagrams().get("DOMAIN_AGGREGATE:aggregate-Order").image())
            .isEqualTo("../domain/aggregate-Order.plantuml.svg");
        assertThat(format.context.diagrams().get("DOMAIN_AGGREGATE:aggregate-Order").html())
            .isEqualTo("../domain/aggregate-Order.html");
        assertThat(format.context.diagrams().get("DOMAIN_AGGREGATE:aggregate-Order").source()).isNull();
        assertThat(format.context.language()).isEqualTo("en");
        assertThat(findings).extracting(Finding::category).containsExactly(FindingCategory.FOREIGN_FILE_IN_TARGET);
    }

    @Test
    @DisplayName("links the architecture page to the overview of the system relative to the output folder")
    void shouldLinkTheArchitecturePageToTheSystem() {
        final RecordingFormat html = new RecordingFormat(DocumentationFormat.HTML);
        final DocumentationPagesService withHtml = new DocumentationPagesService(List.of(html), output);

        withHtml.architecturePage(model(DocumentationSettings.on()), generated(), provenance(), OUTPUT,
            OUTPUT.resolveSibling("system").resolve("index.html"));

        assertThat(html.context.pageLinks()).containsExactly(Map.entry(DocumentationPagesService.SYSTEM_PAGE,
            "../system/index.html"));
        assertThat(html.page.sections().get(0).blocks()).anySatisfy(block -> assertThat(block.toString())
            .contains("page:" + DocumentationPagesService.SYSTEM_PAGE));
    }

    @Test
    @DisplayName("names no system on the architecture page without an overview of it")
    void shouldNameNoSystemWithoutOverview() {
        final RecordingFormat html = new RecordingFormat(DocumentationFormat.HTML);
        final DocumentationPagesService withHtml = new DocumentationPagesService(List.of(html), output);

        withHtml.architecturePage(model(DocumentationSettings.on()), generated(), provenance(), OUTPUT);

        assertThat(html.context.pageLinks()).isEmpty();
        assertThat(html.page.sections().get(0).blocks()).noneSatisfy(block -> assertThat(block.toString())
            .contains("page:"));
    }

    @Test
    @DisplayName("refuses a format without a writer")
    void shouldRefuseAFormatWithoutWriter() {
        final DocumentationSettings asciidoc = new DocumentationSettings(true, DocumentationFormat.ASCIIDOC, null,
            null, 0, null, null, null);

        assertThatThrownBy(() -> service.writeApplication(model(asciidoc), generated(), provenance(), OUTPUT))
            .isInstanceOf(DddlensException.class).hasMessageContaining("asciidoc");
    }

    private static BuiltModel model(final DocumentationSettings settings) {
        final DddlensConfiguration.OutputConfig outputConfig = new DddlensConfiguration.OutputConfig(null, null, null,
            null, null, null, null, null, true, null, null, settings);
        final DddlensConfiguration configuration = new DddlensConfiguration(1, "com.example",
            new DddlensConfiguration.ScopeConfig(List.of("domain.."), null, null), null, null, null, null, null, null,
            outputConfig);
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(Map.of(ORDER, TypeInfo.of(ORDER,
            TypeKind.CLASS))), new TreeMap<>(Map.of(ORDER, new ResolvedRoles(new ResolvedRole(new RoleAssignment(ORDER,
                Role.AGGREGATE_ROOT, null, RoleSource.of(RoleSourceKind.YAML_CLASS, "classes")), null), null))),
            null, null, null);
        return new BuiltModel(model, configuration);
    }

    private static GeneratedOutput generated() {
        return new GeneratedOutput(List.of(OUTPUT.resolve("domain/aggregate-Order.plantuml.svg"),
            OUTPUT.resolve("domain/aggregate-Order.html")), List.of(), OUTPUT.resolve("report.md"), null, null,
            List.of(new DiagramSpec("aggregate-Order", DiagramKind.DOMAIN_AGGREGATE, "Order", List.of(ORDER))));
    }

    private static Provenance provenance() {
        return new Provenance("shop", "1.0", null);
    }

    /**
     * A format that remembers what it rendered.
     */
    private static final class RecordingFormat implements DocumentationPagePort {

        private final DocumentationFormat format;

        private Page page;

        private PageContext context;

        RecordingFormat() {
            this(DocumentationFormat.MARKDOWN);
        }

        RecordingFormat(final DocumentationFormat format) {
            this.format = format;
        }

        @Override
        public DocumentationFormat format() {
            return format;
        }

        @Override
        public Document render(final Page rendered, final PageContext renderedContext) {
            this.page = rendered;
            this.context = renderedContext;
            return new Document(rendered.id() + ".md", "page");
        }
    }

    /**
     * An output that remembers what it was asked to write.
     */
    private static final class RecordingOutput implements PageOutputPort {

        private Path directory;

        private final List<Document> pages = new ArrayList<>();

        private List<String> foreign = List.of();

        @Override
        public PageWriteResult write(final Path target, final List<Document> written, final Set<String> scope) {
            this.directory = target;
            this.pages.addAll(written);
            return new PageWriteResult(List.of(), List.of(), foreign);
        }
    }
}
