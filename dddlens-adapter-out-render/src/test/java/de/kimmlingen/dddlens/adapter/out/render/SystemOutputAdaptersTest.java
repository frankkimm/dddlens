package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.MeshCheck;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ContextRelation;
import de.kimmlingen.dddlens.domain.system.ContextRelation.Origin;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Declared;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.Derived;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.OperationMatch;
import de.kimmlingen.dddlens.domain.system.KindSuggestion;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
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

@DisplayName("Outputs of the system overview")
class SystemOutputAdaptersTest {

    static final TypeRef ORDERS_API = TypeRef.of("com.example.order.api.OrdersApi");
    static final TypeRef PAYMENT_API = TypeRef.of("com.example.payment.api.PaymentApi");
    static final TypeRef OTHER_PAYMENT_API = TypeRef.of("com.example.archive.api.PaymentApi");
    static final TypeRef PAYMENT_CLIENT = TypeRef.of("com.example.order.adapter.out.PaymentRestClient");
    static final TypeRef BANK_CLIENT = TypeRef.of("com.example.payment.adapter.out.BankRestClient");
    static final TypeRef AUDIT_CLIENT = TypeRef.of("com.example.payment.adapter.out.AuditClient");
    static final TypeRef ADAPTER = TypeRef.of("com.example.Adapter");

    @TempDir
    private Path dir;

    /**
     * Example system: order calls payment (derived), payment calls the bank (declared), a shop calls order
     * (declared), the audit client of payment has no target, archive was not analysed.
     *
     * @return the system
     */
    static SystemModel system() {
        final Operation pay = new Operation("pay", "Receipt", List.of(), new HttpEndpoint("POST", "/payments", ""));
        return new SystemModel(
            List.of(
                new ApplicationParticipant("order", null,
                    List.of(new OfferedInterface("order", ORDERS_API, ADAPTER, List.of())),
                    List.of(new UsedInterface("order", PAYMENT_CLIENT, ADAPTER, List.of(pay), List.of()))),
                new ApplicationParticipant("payment", null,
                    List.of(new OfferedInterface("payment", PAYMENT_API, ADAPTER, List.of(pay))),
                    List.of(new UsedInterface("payment", BANK_CLIENT, ADAPTER, List.of(), List.of()),
                        new UsedInterface("payment", AUDIT_CLIENT, ADAPTER, List.of(), List.of()))),
                new ApplicationParticipant("archive", "build failed", null, null),
                new ExternalParticipant(new ExternalSystem("shop", ExternalSystem.Kind.FRONTEND, "Web <shop>")),
                new ExternalParticipant(new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null))),
            List.of(
                new InterfaceRelation(new End("order", PAYMENT_CLIENT), new End("payment", PAYMENT_API),
                    new Derived(List.of(new OperationMatch("POST", "/payments", "pay", "pay")))),
                new InterfaceRelation(new End("payment", BANK_CLIENT), new End("bank", null),
                    new Declared(new SourceLocation(12, 5))),
                new InterfaceRelation(new End("shop", null), new End("order", ORDERS_API), new Declared(null))),
            List.of(
                new ContextRelation("order", "payment", RelationKind.ANTICORRUPTION_LAYER, Origin.SUGGESTED,
                    List.of("models do not appear"), null),
                new ContextRelation("payment", "bank", RelationKind.CUSTOMER_SUPPLIER, Origin.DECLARED, null,
                    List.of(new KindSuggestion(RelationKind.CONFORMIST, "conformist", List.of("BankPort uses X")))),
                new ContextRelation("shop", "order", null, Origin.NONE, null, null)),
            List.of(SystemFinding.of(SystemFinding.Category.UNMATCHED_CLIENT, "payment", "AuditClient", "no target"),
                SystemFinding.of(SystemFinding.Category.UNKNOWN_REFERENCE, "payment", "X", "error")));
    }

    @Test
    @DisplayName("write both diagrams as nomnoml, PlantUML and HTML page")
    void shouldWriteDiagrams() throws IOException {
        final List<Path> written = new SystemDiagramAdapter().write(system(), settings("en"));

        assertThat(written).extracting(path -> path.getFileName().toString()).containsExactly(
            "graphre-0.1.3.js", "graphre-LICENSE.txt", "nomnoml-1.7.0.js", "nomnoml-LICENSE.txt",
            "system-components.html", "system-components.nomnoml", "system-components.puml",
            "system-context-map.html", "system-context-map.nomnoml", "system-context-map.puml");
        final String components = read("system-components.nomnoml");
        assertThat(components).contains("[<application> order]", "[<notanalysed> archive]", "[<frontend> shop]",
            "[<partner> bank]", "[order] - [<lollipop> OrdersApi]",
            "[order] - [<client> PaymentRestClient]", "[<client> PaymentRestClient] -> [<lollipop> PaymentApi]",
            "[payment] - [<client> BankRestClient]", "[<client> BankRestClient] --> [bank]",
            "[shop] --> [<lollipop> OrdersApi]", "[payment] - [<client> AuditClient]",
            "[<client> AuditClient] -> [<socket> AuditClient?]", "[<LG> Legend |",
            "-> derived from the code", "- - -> declared in the workspace file",
            "X? — client without matching interface");
        assertThat(read("system-components.puml")).startsWith("@startuml").contains("<<partner>>",
            "<<not analysed>>", "interface \"AuditClient?\" <<unresolved>>", " ..> ", " --> ").endsWith("@enduml\n");
        assertThat(read("system-context-map.nomnoml")).contains(
            "[order] D --> U ACL? [payment]", "ACL — Anticorruption Layer", "? — suggested by dddlens, not declared",
            "[<context> Bounded context (application)]", "#spacing: 120",
            "[payment] D -> U C/S [bank]", "[shop] D -> U [order]", "[<context> order]");
        assertThat(read("system-context-map.puml")).contains("\"D\" ..> \"U\"",
            "//ACL?//", ": C/S", "legend top left", "|<#D5E8D4> Bounded context (application) |",
            "rectangle \"order\" <<bounded context>> as",
            "| C/S — Customer/Supplier |");
        assertThat(read("system-context-map.html")).contains("System – context map", "href=\"index.html\"");
    }

    @Test
    @DisplayName("write the report with participants, connections, relationships and findings, also in German")
    void shouldWriteReport() throws IOException {
        final Path report = new SystemReportAdapter().write(system(), settings("de"));

        final String html = Files.readString(report, StandardCharsets.UTF_8);
        assertThat(report.getFileName().toString()).isEqualTo("index.html");
        assertThat(html).contains("<html lang=\"de\">", "System – Bericht",
            "3 Anwendung(en), 2 externe(s) System(e), 3 Verbindung(en), 3 Beziehung(en), 1 Fehler, 1 Warnung(en)",
            "href=\"system-components.html\"", "Web &lt;shop&gt;", "nicht analysiert (build failed)",
            "abgeleitet: <ul><li>POST /payments (pay → pay)</li></ul>", "deklariert, line 12, column 5",
            "Anticorruption Layer", "Vorschlag", "Conformist (conformist: BankPort uses X)",
            "<td class=\"error\">error</td>", "unmatched-client");
        assertThat(new SystemReportAdapter().write(new SystemModel(null, null, null, null), settings("en")))
            .content(StandardCharsets.UTF_8).contains("No findings.");
    }

    @Test
    @DisplayName("mark classifications and planned systems in the diagrams and the report")
    void shouldMarkClassificationAndPlannedSystems() throws IOException {
        final SystemModel system = new SystemModel(List.of(
            new ApplicationParticipant("order", null, null, null, Classification.CORE, null),
            new ApplicationParticipant("billing", null, null, null, Classification.SUPPORTING, null),
            new ExternalParticipant(new ExternalSystem("registry", ExternalSystem.Kind.PARTNER, "keys",
                Classification.GENERIC, SystemStatus.PLANNED))),
            List.of(new InterfaceRelation(new End("order", null), new End("registry", null), new Declared(null))),
            List.of(new ContextRelation("order", "registry", null, Origin.NONE, null, null)), null);

        new SystemDiagramAdapter().write(system, settings("en"));
        final Path report = new SystemReportAdapter().write(system, settings("de"));

        assertThat(read("system-context-map.nomnoml")).contains("#.core: fill=#A9D18E bold",
            "#.planned: fill=#F5F5F5 stroke=#9E9E9E dashed", "[<core> order | «core»]",
            "[<context> billing | «supporting»]", "[<planned> registry | «generic» (planned)]",
            "«core» — core domain (stronger colour)", "«generic» — generic subdomain",
            "[<planned> planned system, not connected yet]", "[order] D -> U [registry]");
        assertThat(read("system-context-map.puml")).contains(
            "rectangle \"order\" <<bounded context>> <<core>> as p2 #A9D18E;line.bold",
            "rectangle \"registry\\n(planned)\" <<partner>> <<planned>> <<generic>> as p3",
            "p2 \"D\" -[#9E9E9E,dashed]-> \"U\" p3");
        assertThat(read("system-components.nomnoml")).contains("[<planned> registry | (planned)]")
            .doesNotContain("«core»");
        assertThat(read("system-components.puml")).contains("p2 .[#9E9E9E,dashed].> p3");
        assertThat(Files.readString(report, StandardCharsets.UTF_8)).contains("<th>Einstufung</th>",
            "<th>Bounded Contexts</th>", "<td>core</td>", "<td>geplant — keys</td>");
    }

    @Test
    @DisplayName("label the edges with the rules of network and mesh")
    void shouldLabelTheEdgesWithTheMesh() throws IOException {
        final SystemModel system = system().withDeployment(DeploymentModel.NONE.withAnalyses(List.of(), List.of(),
            List.of(new MeshCheck.MeshRule("order", "payment", "test", MeshCheck.Kind.CONNECTION,
                "3 retries, timeout 5s", "VirtualService/payment"), new MeshCheck.MeshRule("order", "payment",
                    "prod", MeshCheck.Kind.CONNECTION, "mTLS ISTIO_MUTUAL", "DestinationRule/payment"),
                new MeshCheck.MeshRule("order", "payment", "test", MeshCheck.Kind.PERMISSION, "namespace shop",
                    "AuthorizationPolicy/payment"))), Catalog.NONE, List.of());

        new SystemDiagramAdapter().write(system, settings("en"));

        assertThat(read("system-components.nomnoml")).contains("[<client> PaymentRestClient] -> test: 3 retries, "
            + "timeout 5s / prod: mTLS ISTIO_MUTUAL [<lollipop> PaymentApi]").doesNotContain("namespace shop");
        assertThat(read("system-components.puml")).contains(" : test: 3 retries, timeout 5s\\nprod: "
            + "mTLS ISTIO_MUTUAL");
    }

    @Test
    @DisplayName("shorten type names only as far as they stay unique")
    void shouldShortenNames() {
        final Map<TypeRef, String> names = SystemTexts.shortNames(List.of(PAYMENT_API, OTHER_PAYMENT_API,
            ORDERS_API, ORDERS_API));

        assertThat(names).containsEntry(ORDERS_API, "OrdersApi").containsEntry(PAYMENT_API, "payment.api.PaymentApi")
            .containsEntry(OTHER_PAYMENT_API, "archive.api.PaymentApi");
    }

    private SystemSettings settings(final String language) {
        return new SystemSettings(dir.resolve("system"), false, language, false);
    }

    private String read(final String name) throws IOException {
        return Files.readString(dir.resolve("system").resolve(name), StandardCharsets.UTF_8);
    }
}
