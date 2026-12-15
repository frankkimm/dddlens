package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.usecase.ConfiguredAccess;
import de.kimmlingen.dddlens.domain.usecase.UseCaseSelection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("YamlConfigurationAdapter")
class YamlConfigurationAdapterTest {

    private static final String HEADER = """
        version: 1
        basePackage: com.example
        scope:
          packages: [domain..]
        """;

    private final YamlConfigurationAdapter adapter = new YamlConfigurationAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads a complete configuration including aliases and role lists")
    void shouldReadCompleteConfiguration() throws IOException {
        final var configuration = adapter.load(write("""
            version: 1
            basePackage: com.example.shop
            scope:
              packages: [domain.., application..]
              ignorePackages: [..mapper..]
              ignoreClasses: [domain.error.ErrorCode]
            sources:
              jmolecules: false
            heuristics:
              inheritRoleToSubtypes: true
            rules:
              - { id: ids, package: domain.., kind: record, nameSuffix: Id, role: IDENTITY, priority: 10 }
              - { package: domain.., kind: record, role: VALUE_OBJECT }
            classes:
              - { class: domain.Order, role: AGGREGATE_ROOT, identity: orderId }
              - { class: application.port.out.OrderRepository, role: REPOSITORY, aggregate: domain.Order }
              - { class: application.port.in.PlaceOrderUseCase, role: [APPLICATION_SERVICE, IN_PORT] }
              - { class: application.port.out.OrderQueryPort, role: OUT_PORT, readsFrom: [domain.Order] }
              - { class: domain.legacy.Helper, role: IGNORE }
              - { class: application.model.ImportResult, role: APPLICATION_MODEL }
            adapters:
              apiModelPackage: api..model
              in: { package: adapter.in.., exclude: [adapter.in.TestController] }
              out:
                package: adapter.out..
                portPackage: application.port.out..
                schema: { liquibaseChangelogs: db/changelog }
                groups:
                  Order: [adapter.out.OrderPersistenceAdapter]
            diagrams:
              aggregateFlows: { domain.Order: [application.model.OrderSummary] }
              topics:
                Payment: { flowsTo: [application.service.PaymentService] }
              adapters: true
              sequences: true
            output:
              language: de
              fileNames: legacy-de
              overviewName: shop-domain
            """));

        assertThat(configuration.version()).isEqualTo(1);
        assertThat(configuration.scope().ignorePackages()).containsExactly("..mapper..");
        assertThat(configuration.sources().jmolecules()).isFalse();
        assertThat(configuration.sources().dlcMarkers()).isTrue();
        assertThat(configuration.heuristics().inheritRoleToSubtypes()).isTrue();
        assertThat(configuration.rules()).hasSize(2);
        assertThat(configuration.rules().getFirst().kind()).isEqualTo(TypeKind.RECORD);
        assertThat(configuration.rules().getFirst().priority()).isEqualTo(10);
        assertThat(configuration.rules().get(1).id()).isEqualTo("rules[1]");
        assertThat(configuration.classes().get(2).roles())
            .containsExactly(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT);
        assertThat(configuration.classes().get(3).roles()).containsExactly(Role.SECONDARY_PORT);
        assertThat(configuration.classes().get(4).ignore()).isTrue();
        assertThat(configuration.classes().get(5).roles()).containsExactly(Role.APPLICATION_MODEL);
        assertThat(configuration.adapters().liquibase()).isEqualTo("db/changelog");
        assertThat(configuration.adapters().groups()).containsKey("Order");
        assertThat(configuration.diagrams().topics()).containsKey("Payment");
        assertThat(configuration.output().language()).isEqualTo("de");
        assertThat(configuration.output().overviewName()).isEqualTo("shop-domain");
    }

    @Test
    @DisplayName("rejects an unknown key with line and column")
    void shouldRejectUnknownKey() throws IOException {
        final Path file = write("""
            version: 1
            basePackage: com.example
            scope:
              packages: [domain..]
              colour: red
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("unknown key 'colour'")
            .hasMessageContaining("(scope.colour)")
            .hasMessageContaining("line ");
    }

    @Test
    @DisplayName("rejects a key given twice with file, line and key")
    void shouldRejectDuplicateKey() throws IOException {
        final Path file = write("""
            version: 1
            basePackage: com.example
            scope:
              packages: [domain..]
            scope:
              packages: [application..]
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining(file.getFileName() + " at line 5")
            .hasMessageContaining("key 'scope' is given twice in the same section");
    }

    @Test
    @DisplayName("rejects an unknown role with its position")
    void shouldRejectUnknownRole() throws IOException {
        final Path file = write("""
            version: 1
            basePackage: com.example
            scope:
              packages: [domain..]
            classes:
              - { class: domain.Order, role: AGGREGATE }
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("unknown role")
            .hasMessageContaining("(classes[0].role)")
            .hasMessageContaining("line 6");
    }

    @Test
    @DisplayName("rejects a missing mandatory key")
    void shouldRejectMissingMandatoryKey() throws IOException {
        final Path file = write("""
            version: 1
            scope:
              packages: [domain..]
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("basePackage");
    }

    @Test
    @DisplayName("reports a missing file")
    void shouldReportMissingFile() {
        assertThatThrownBy(() -> adapter.load(dir.resolve("missing.yaml")))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("not found");
    }

    @Test
    @DisplayName("writes the model export unless the configuration switches it off")
    void shouldReadModelExportSwitch() throws IOException {
        final String base = """
            version: 1
            basePackage: com.example
            scope:
              packages: [domain..]
            """;

        final String otherOption = base + """
            output:
              language: de
            """;
        final String switchedOff = base + """
            output:
              modelExport: false
            """;

        assertThat(adapter.load(write(base)).output().modelExport()).isTrue();
        assertThat(adapter.load(write(otherOption)).output().modelExport()).isTrue();
        assertThat(adapter.load(write(switchedOff)).output().modelExport()).isFalse();
    }

    @Test
    @DisplayName("rejects a model export switch that is no boolean, naming the key")
    void shouldRejectInvalidModelExportSwitch() throws IOException {
        final Path file = write("""
            version: 1
            basePackage: com.example
            scope:
              packages: [domain..]
            output:
              modelExport: sometimes
            """);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("(output.modelExport)");
    }

    @Test
    @DisplayName("applies the defaults of images and page: by default with images, without svg neither is used")
    void shouldApplyTheDefaultsOfImagesAndPage() throws IOException {
        final var output = adapter.load(write(HEADER)).output();
        final var plain = adapter.load(write(HEADER + """
            output:
              formats: [plantuml, html]
            """)).output();
        final var legacy = adapter.load(write(HEADER + """
            output:
              fileNames: legacy-de
              formats: [plantuml, svg]
            """)).output();

        assertThat(output.svg()).isEqualTo(ImageSettings.defaults());
        assertThat(output.rendersImages()).isTrue();
        assertThat(output.writesPage()).isTrue();
        assertThat(plain.rendersImages()).isFalse();
        assertThat(plain.writesPage()).isFalse();
        assertThat(legacy.rendersImages()).isTrue();
        assertThat(legacy.writesPage()).isTrue();
        assertThat(legacy.page()).isEqualTo(new PageSettings(true, ImageSource.PLANTUML, "diagramme.md"));
    }

    @Test
    @DisplayName("reads images and page with all keys")
    void shouldReadImagesAndPage() throws IOException {
        final var output = adapter.load(write(HEADER + """
            output:
              formats: [nomnoml, plantuml, html, svg]
              svg:
                sources: [plantuml, nomnoml]
                layout: graphviz-local
                background: transparent
                versions: { plantuml: 1.2025.10, nomnoml: 1.7.0, graphviz: 3.31.0 }
                timeout: 90s
                isolation: in-process
              page:
                source: nomnoml
                name: bilder.md
            """)).output();

        assertThat(output.svg()).isEqualTo(new ImageSettings(Set.of(ImageSource.PLANTUML, ImageSource.NOMNOML),
            ImageLayout.GRAPHVIZ_LOCAL, ImageBackground.TRANSPARENT, new TreeMap<>(Map.of("plantuml", "1.2025.10",
                "nomnoml", "1.7.0", "graphviz", "3.31.0")), Duration.ofSeconds(90), ImageIsolation.IN_PROCESS));
        assertThat(output.page()).isEqualTo(new PageSettings(true, ImageSource.NOMNOML, "bilder.md"));
    }

    @Test
    @DisplayName("shows nomnoml images on the page if only they are rendered, and can switch the page off")
    void shouldChooseThePageSourceAndSwitchThePageOff() throws IOException {
        final var nomnoml = adapter.load(write(HEADER + """
            output:
              formats: [svg]
              svg: { sources: [nomnoml] }
            """)).output();
        final var off = adapter.load(write(HEADER + """
            output:
              formats: [svg]
              page: { enabled: false }
            """)).output();

        assertThat(nomnoml.page().source()).isEqualTo(ImageSource.NOMNOML);
        assertThat(off.writesPage()).isFalse();
    }

    @Test
    @DisplayName("rejects unknown formats and values with line, column and the allowed values")
    void shouldRejectUnknownFormatsAndValues() throws IOException {
        assertInvalid("""
            output:
              formats: [nomnoml, png]
            """, "at line 6, column 22 (output.formats[1]): unknown format 'png'; expected one of nomnoml, plantuml,"
                + " html, svg");
        assertInvalid("""
            output:
              formats: [svg]
              svg:
                layout: dot
            """, "at line 8, column 13 (output.svg.layout): unknown value 'dot'; expected one of graphviz, smetana,"
                + " graphviz-local");
        assertInvalid("""
            output:
              formats: [svg]
              svg: { sources: [plantuml, mermaid] }
            """, "(output.svg.sources[1]): unknown value 'mermaid'; expected one of plantuml, nomnoml");
        assertInvalid("""
            output:
              svg: { background: black }
            """, "(output.svg.background): unknown value 'black'; expected one of white, transparent");
        assertInvalid("""
            output:
              svg: { isolation: thread }
            """, "(output.svg.isolation): unknown value 'thread'; expected one of process, in-process");
        assertInvalid("""
            output:
              svg: { versions: { mermaid: 11 } }
            """, "(output.svg.versions.mermaid): unknown library 'mermaid'; expected one of plantuml, nomnoml,"
                + " graphviz");
        assertInvalid("""
            output:
              svg: { timeout: soon }
            """, "(output.svg.timeout): invalid duration 'soon'");
        assertInvalid("""
            output:
              svg: { timeout: 0s }
            """, "(output.svg.timeout): the time limit must be positive");
        assertInvalid("""
            output:
              page: { source: mermaid }
            """, "(output.page.source): unknown value 'mermaid'");
        assertInvalid("""
            output:
              svg: { mode: fast }
            """, "unknown key 'mode'");
    }

    @Test
    @DisplayName("rejects a page without images and a page whose images are not rendered")
    void shouldRejectAPageThatCannotBeWritten() throws IOException {
        assertInvalid("""
            output:
              formats: [plantuml]
              page: { enabled: true }
            """, "(output.page.enabled): the diagram page needs the format svg in formats");
        assertInvalid("""
            output:
              formats: [svg]
              svg: { sources: [plantuml] }
              page: { source: nomnoml }
            """, "(output.page.source): the images of nomnoml are not rendered; add it to svg.sources");
    }

    @Test
    @DisplayName("accepts images without the text files they are rendered from")
    void shouldAcceptImagesWithoutTextFormats() throws IOException {
        final var output = adapter.load(write(HEADER + """
            output:
              formats: [html, svg]
              svg: { sources: [plantuml, nomnoml] }
            """)).output();

        assertThat(output.formats()).containsExactly("html", "svg");
        assertThat(output.svg().sources()).containsExactly(ImageSource.PLANTUML, ImageSource.NOMNOML);
    }

    @Test
    @DisplayName("draws one diagram per area of the domain picture unless switched off")
    void shouldReadTheSwitchOfTheAreaDiagrams() throws IOException {
        assertThat(adapter.load(write(HEADER)).diagrams().perArea()).isTrue();
        assertThat(adapter.load(write(HEADER + "diagrams:\n  perArea: false\n")).diagrams().perArea()).isFalse();
    }

    @Test
    @DisplayName("reads the switch of the sequence diagrams for queries, off by default")
    void shouldReadTheSwitchOfTheAllUseCases() throws IOException {
        assertThat(adapter.load(write(HEADER)).diagrams().allUseCases()).isFalse();
        assertThat(adapter.load(write(HEADER + "diagrams:\n  allUseCases: true\n")).diagrams().allUseCases())
            .isTrue();
    }

    @Test
    @DisplayName("reads the views of the use cases, on by default, as switch or with their settings")
    void shouldReadTheUseCaseViews() throws IOException {
        assertThat(adapter.load(write(HEADER)).diagrams().useCases())
            .isEqualTo(DddlensConfiguration.UseCasesConfig.defaults());
        assertThat(adapter.load(write(HEADER + "diagrams:\n  useCases: false\n")).diagrams().useCases().enabled())
            .isFalse();
        final DddlensConfiguration.UseCasesConfig detailed = adapter.load(write(HEADER + """
            diagrams:
              useCases:
                select: Writing
                include: [application.port.in.PlaceOrderUseCase]
                exclude: [application.port.in.FindOrderUseCase]
                maxParticipantsPerLayer: 8
            """)).diagrams().useCases();
        assertThat(detailed.enabled()).isTrue();
        assertThat(detailed.select()).isEqualTo(UseCaseSelection.WRITING);
        assertThat(detailed.include()).containsExactly("application.port.in.PlaceOrderUseCase");
        assertThat(detailed.exclude()).containsExactly("application.port.in.FindOrderUseCase");
        assertThat(detailed.maxParticipantsPerLayer()).isEqualTo(8);
    }

    @Test
    @DisplayName("rejects an unknown selection, a size limit below one, an unknown key and a list for the use cases")
    void shouldRejectInvalidUseCaseViews() throws IOException {
        assertInvalidDiagrams("  useCases: { select: reading }\n", "select");
        assertInvalidDiagrams("  useCases: { maxParticipantsPerLayer: 0 }\n", "maxParticipantsPerLayer");
        assertInvalidDiagrams("  useCases: { depth: 3 }\n", "depth");
        assertInvalidDiagrams("  useCases: [a]\n", "useCases");
    }

    @Test
    @DisplayName("reads the access of port methods to tables with exceptions per table")
    void shouldReadTheAccessOfPortMethods() throws IOException {
        final DddlensConfiguration.UseCasesConfig useCases = adapter.load(write(HEADER + """
            diagrams:
              useCases:
                access:
                  - { method: application.port.out.OrderPort.process, access: Write }
                  - { method: OrderPort.sync, tables: { audit: none, customers: READ } }
            """)).diagrams().useCases();

        assertThat(useCases.access()).extracting(DddlensConfiguration.AccessConfig::type,
            DddlensConfiguration.AccessConfig::methodName, DddlensConfiguration.AccessConfig::access)
            .containsExactly(tuple("application.port.out.OrderPort", "process", ConfiguredAccess.WRITE),
                tuple("OrderPort", "sync", null));
        assertThat(useCases.access().get(1).tables()).containsEntry("audit", ConfiguredAccess.NONE)
            .containsEntry("customers", ConfiguredAccess.READ);
        assertThat(adapter.load(write(HEADER)).diagrams().useCases().access()).isEmpty();
    }

    @Test
    @DisplayName("rejects an unknown access, a method without type and an entry without access or tables")
    void shouldRejectInvalidAccess() throws IOException {
        assertInvalidDiagrams("  useCases: { access: [ { method: OrderPort.process, access: sometimes } ] }\n",
            "read, write or none");
        assertInvalidDiagrams("  useCases: { access: [ { method: OrderPort.x, tables: { orders: maybe } } ] }\n",
            "table orders");
        assertInvalidDiagrams("  useCases: { access: [ { method: process, access: write } ] }\n", "Type.method");
        assertInvalidDiagrams("  useCases: { access: [ { method: OrderPort.process } ] }\n", "needs access or tables");
    }

    private void assertInvalidDiagrams(final String diagrams, final String message) throws IOException {
        final Path file = write(HEADER + "diagrams:\n" + diagrams);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining(message);
    }

    private void assertInvalid(final String output, final String message) throws IOException {
        final Path file = write(HEADER + output);

        assertThatThrownBy(() -> adapter.load(file))
            .isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-001")
            .hasMessageContaining("dddlens.yaml")
            .hasMessageContaining(message);
    }

    @Test
    @DisplayName("lets all conventions hold without the section and switches single ones off")
    void shouldReadTheConventions() throws IOException {
        assertThat(adapter.load(write(HEADER)).conventions().switchedOff()).isEmpty();

        final var configuration = adapter.load(write(HEADER + """
            conventions:
              technicalPackages: false
              nestedTypes: true
            """));

        assertThat(configuration.conventions().switchedOff()).containsExactly(Convention.TECHNICAL_PACKAGES);
        assertThat(configuration.conventions().holds(Convention.NESTED_TYPES)).isTrue();
    }

    @Test
    @DisplayName("refuses an unknown convention and names the known ones")
    void shouldRefuseAnUnknownConvention() throws IOException {
        final Path file = write(HEADER + """
            conventions:
              technicalPackage: false
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("unknown convention 'technicalPackage'").hasMessageContaining("technicalPackages");
    }

    @Test
    @DisplayName("reads per table whether it is a handover between use cases")
    void shouldReadTheHandoverTables() throws IOException {
        assertThat(adapter.load(write(HEADER)).handoverTables()).isEmpty();

        final var configuration = adapter.load(write(HEADER + """
            tables:
              EVENT_OUTBOX: { handover: true }
              ORDERS: { handover: false }
              NOTES: {}
            """));

        assertThat(configuration.handoverTables()).containsExactly(java.util.Map.entry("EVENT_OUTBOX", true),
            java.util.Map.entry("ORDERS", false));
    }

    private Path write(final String content) throws IOException {
        final Path file = dir.resolve("dddlens.yaml");
        Files.writeString(file, content);
        return file;
    }
}
