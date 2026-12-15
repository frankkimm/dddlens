package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.OutputFormats;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.system.ChannelUse;
import de.kimmlingen.dddlens.domain.system.DeclaredRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationContracts;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("YamlWorkspaceAdapter with system declarations")
class YamlWorkspaceAdapterSystemTest {

    private static final String APPLICATIONS = """
        applications:
          - name: order
            analysis: com.example:order:1.0
            pathPrefix: /api
          - name: payment
            analysis: com.example:payment:1.0
        """;

    private final YamlWorkspaceAdapter adapter = new YamlWorkspaceAdapter();

    @TempDir
    private Path dir;

    @Test
    @DisplayName("reads formats, images and page of the system next to its output directory")
    void shouldReadImagesOfTheSystem() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            system:
              output: docs/system
              formats: [plantuml, svg]
              svg: { layout: smetana }
              page: { source: plantuml }
            """ + APPLICATIONS));
        final Workspace plain = adapter.load(write("version: 1\n" + APPLICATIONS));

        assertThat(workspace.system().output()).isEqualTo(dir.resolve("docs/system"));
        assertThat(workspace.system().formats()).containsExactly("plantuml", "svg");
        assertThat(workspace.system().svg().layout()).isEqualTo(ImageLayout.SMETANA);
        assertThat(workspace.system().page()).isEqualTo(PageSettings.defaults());
        assertThat(workspace.system().writesPage()).isTrue();
        // without formats the system takes the default, with images
        assertThat(plain.system().formats()).isEqualTo(OutputFormats.DEFAULT);
        assertThat(plain.system().rendersImages()).isTrue();
    }

    @Test
    @DisplayName("rejects unknown formats and a page without images of the system with the position")
    void shouldRejectInvalidImagesOfTheSystem() throws IOException {
        final Path format = write("""
            version: 1
            system:
              formats: [png]
            """ + APPLICATIONS);

        assertThatThrownBy(() -> adapter.load(format)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("at line 3, column 13 (system.formats[0]): unknown format 'png'");
        final Path page = write("""
            version: 1
            system:
              formats: [plantuml]
              page: { enabled: true }
            """ + APPLICATIONS);

        assertThatThrownBy(() -> adapter.load(page)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("(system.page.enabled): the diagram page needs the format svg in formats");
    }

    @Test
    @DisplayName("reads system settings, external systems and relations with their positions")
    void shouldReadDeclarations() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            system:
              output: docs/system
              language: de
              strict: true
            """ + APPLICATIONS + """
            externalSystems:
              - name: shop
                kind: frontend
                description: Web shop
              - name: bank
                kind: Partner
            relations:
              - from: shop
                to: order
                interface: OrdersApi
                kind: open-host-service
              - from: payment
                client: BankRestClient
                to: bank
                prefix: /v1
            """));

        assertThat(workspace.system().output()).isEqualTo(dir.resolve("docs/system"));
        assertThat(workspace.system().explicitOutput()).isTrue();
        assertThat(workspace.system().language()).isEqualTo("de");
        assertThat(workspace.system().strict()).isTrue();
        assertThat(workspace.application("order").pathPrefix()).isEqualTo("/api");
        assertThat(workspace.externalSystems()).containsExactly(
            new ExternalSystem("shop", ExternalSystem.Kind.FRONTEND, "Web shop"),
            new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null));
        assertThat(workspace.relations()).containsExactly(
            new DeclaredRelation("shop", "order", null, "OrdersApi", RelationKind.OPEN_HOST_SERVICE, null,
                new SourceLocation(19, 5)),
            new DeclaredRelation("payment", "bank", "BankRestClient", null, null, "/v1",
                new SourceLocation(23, 5)));
    }

    @Test
    @DisplayName("reads a database declared as external system")
    void shouldReadDeclaredDatabase() throws IOException {
        final Workspace workspace = adapter.load(write("version: 1\n" + APPLICATIONS + """
            externalSystems:
              - name: orders-db
                kind: database
                description: Shared database of the orders
            """));

        assertThat(workspace.externalSystems()).containsExactly(new ExternalSystem("orders-db",
            ExternalSystem.Kind.DATABASE, "Shared database of the orders"));
    }

    @Test
    @DisplayName("keeps a workspace file without system declarations valid and uses the defaults")
    void shouldUseDefaults() throws IOException {
        final Workspace workspace = adapter.load(write("version: 1\n" + APPLICATIONS));

        assertThat(workspace.system().output()).isEqualTo(dir.resolve("system"));
        assertThat(workspace.system().explicitOutput()).isFalse();
        assertThat(workspace.system().strict()).isFalse();
        assertThat(workspace.externalSystems()).isEmpty();
        assertThat(workspace.relations()).isEmpty();
    }

    @Test
    @DisplayName("rejects unknown kinds and languages with the position")
    void shouldRejectUnknownValues() throws IOException {
        final Path kind = write("version: 1\n" + APPLICATIONS + """
            relations:
              - from: order
                client: C
                to: payment
                kind: acl
            """);
        assertThatThrownBy(() -> adapter.load(kind)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("line 9, column 5 (relations[0])")
            .hasMessageContaining("unknown kind 'acl'; known: partnership, shared-kernel");

        final Path external = write("version: 1\n" + APPLICATIONS + """
            externalSystems:
              - name: shop
                kind: website
            """);
        assertThatThrownBy(() -> adapter.load(external)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("(externalSystems[0]): unknown kind 'website'; known: frontend, partner");

        final Path language = write("version: 1\nsystem:\n  language: fr\n" + APPLICATIONS);
        assertThatThrownBy(() -> adapter.load(language)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("(system.language): unsupported language 'fr'");
    }

    @Test
    @DisplayName("reports broken rules of the declarations with the position of the relation")
    void shouldReportBrokenRules() throws IOException {
        final Path file = write("version: 1\n" + APPLICATIONS + """
            relations:
              - from: order
                to: nowhere
              - from: unknown
                to: order
            """);

        assertThatThrownBy(() -> adapter.load(file)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("relation from order to nowhere at line 9, column 5: unknown participant nowhere")
            .hasMessageContaining("name the client of order")
            .hasMessageContaining("relation from unknown to order at line 11, column 5: unknown participant unknown");
    }

    @Test
    @DisplayName("reads the classification of applications and external systems and the status of external systems")
    void shouldReadClassificationAndStatus() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
                classification: core
              - name: payment
                analysis: com.example:payment:1.0
            externalSystems:
              - name: registry
                kind: partner
                classification: Generic
                status: planned
            """));

        assertThat(workspace.application("order").classification()).isEqualTo(Classification.CORE);
        assertThat(workspace.application("payment").classification()).isNull();
        assertThat(workspace.externalSystems()).singleElement().satisfies(external -> {
            assertThat(external.classification()).isEqualTo(Classification.GENERIC);
            assertThat(external.status()).isEqualTo(SystemStatus.PLANNED);
            assertThat(external.planned()).isTrue();
        });
    }

    @Test
    @DisplayName("rejects an unknown classification or status with position and known values, and an application status")
    void shouldRejectUnknownClassificationAndStatus() throws IOException {
        assertThatThrownBy(() -> adapter.load(write("version: 1\n" + APPLICATIONS.replace("pathPrefix: /api",
            "classification: central"))))
            .isInstanceOf(DddlensException.class).hasMessageContaining("applications[0]")
            .hasMessageContaining("unknown classification 'central'; known: core, supporting, generic");
        assertThatThrownBy(() -> adapter.load(write("version: 1\n" + APPLICATIONS + """
            externalSystems:
              - name: registry
                kind: partner
                status: someday
            """))).isInstanceOf(DddlensException.class).hasMessageContaining("externalSystems[0]")
            .hasMessageContaining("unknown status 'someday'; known: active, planned");
        assertThatThrownBy(() -> adapter.load(write("version: 1\n" + APPLICATIONS.replace("pathPrefix: /api",
            "status: planned")))).isInstanceOf(DddlensException.class).hasMessageContaining("status");
    }

    @Test
    @DisplayName("reads contracts and channels of applications and the channels of external systems")
    void shouldReadContractsAndChannels() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
                apis:
                  - contracts/asyncapi.yaml
                  - artifact: com.example:order-events:1.0
                channels:
                  - { key: events.address, contract: orderEvents }
              - name: payment
                analysis: com.example:payment:1.0
            externalSystems:
              - name: billing
                kind: partner
                receives:
                  - { contract: orderEvents, subscription: billing }
                sends: []
            """));

        final ApplicationContracts order = workspace.contracts("order");
        assertThat(order.apis()).extracting(ApiSource::kind).containsExactly(ApiSource.Kind.FILE,
            ApiSource.Kind.ARTIFACT);
        assertThat(order.channels()).containsExactly(new ApplicationContracts.ChannelDeclaration("events.address",
            "orderEvents"));
        assertThat(workspace.contracts("payment").isEmpty()).isTrue();
        assertThat(workspace.contracts()).hasSize(1);
        assertThat(workspace.external("billing").receives()).containsExactly(new ChannelUse("orderEvents",
            "billing"));
        assertThat(workspace.external("billing").sends()).isEmpty();
        assertThatThrownBy(() -> adapter.load(write("version: 1\n" + APPLICATIONS.replace("pathPrefix: /api",
            "apis: [{ file: x.yaml }]")))).isInstanceOf(DddlensException.class)
            .hasMessageContaining("applications[0]").hasMessageContaining("an entry of apis");
    }

    @Test
    @DisplayName("reads the specifications an application uses and names the key of a wrong entry")
    void shouldReadConsumedSpecifications() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
                consumesApis:
                  - specs/payment.yaml
                  - artifact: com.example:payment-api:1.0
              - name: payment
                analysis: com.example:payment:1.0
            """));

        final ApplicationContracts order = workspace.contracts("order");
        assertThat(order.consumesApis()).extracting(ApiSource::kind).containsExactly(ApiSource.Kind.FILE,
            ApiSource.Kind.ARTIFACT);
        assertThat(order.apis()).isEmpty();
        assertThat(order.isEmpty()).isFalse();
        assertThatThrownBy(() -> adapter.load(write("version: 1\n" + APPLICATIONS.replace("pathPrefix: /api",
            "consumesApis: [{ file: x.yaml }]")))).isInstanceOf(DddlensException.class)
            .hasMessageContaining("applications[0]").hasMessageContaining("an entry of consumesApis");
    }

    @Test
    @DisplayName("liest das System von Anwendungen, Frontends und externen Systemen, getrennt vom Block system")
    void shouldReadSystemOfTheBoxes() throws IOException {
        final Workspace workspace = adapter.load(write("""
            version: 1
            system:
              output: overview
            applications:
              - name: order
                analysis: com.example:order:1.0
                system: shop
              - name: payment
                analysis: com.example:payment:1.0
            frontends:
              - name: shop-web
                directory: web
                system: shop
            externalSystems:
              - name: bank
                kind: partner
                system: " billing "
              - name: archive
                kind: partner
            """));

        assertThat(workspace.applications()).extracting(Application::system).containsExactly("shop", null);
        assertThat(workspace.frontends()).singleElement().satisfies(frontend ->
            assertThat(frontend.system()).isEqualTo("shop"));
        assertThat(workspace.externalSystems()).extracting(ExternalSystem::system).containsExactly("billing", null);
        assertThat(workspace.system().output().getFileName()).isEqualTo(Path.of("overview"));
    }

    @Test
    @DisplayName("weist ein System mit ungültigem Namen mit Zeile und Spalte ab")
    void shouldRejectInvalidSystemName() throws IOException {
        final Path application = write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
                system: shop web
            """);
        assertThatThrownBy(() -> adapter.load(application)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("at line 3, column").hasMessageContaining("invalid system 'shop web'");
        final Path external = write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
            externalSystems:
              - name: bank
                kind: partner
                system: "a/b"
            """);
        assertThatThrownBy(() -> adapter.load(external)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("externalSystems[0]").hasMessageContaining("invalid system 'a/b'");
        final Path frontend = write("""
            version: 1
            applications:
              - name: order
                analysis: com.example:order:1.0
            frontends:
              - name: web
                directory: web
                system: "x y"
            """);
        assertThatThrownBy(() -> adapter.load(frontend)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-004").hasMessageContaining("at line 6, column 5 (frontends[0])")
            .hasMessageContaining("invalid system 'x y'");
    }

    private Path write(final String content) throws IOException {
        return Files.writeString(dir.resolve("dddlens-workspace.yaml"), content, StandardCharsets.UTF_8);
    }
}
