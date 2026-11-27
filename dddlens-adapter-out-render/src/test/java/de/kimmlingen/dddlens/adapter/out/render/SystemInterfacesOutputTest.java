package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation.End;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.UsedInterface;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Diagrams and report of the system with the interfaces found in the code")
class SystemInterfacesOutputTest {

    private static final TypeRef REST = TypeRef.of("com.example.order.web.OrdersController");
    private static final TypeRef WEB = TypeRef.of("com.example.order.web.PagesController");
    private static final TypeRef CLIENT = TypeRef.of("com.example.order.client.AuditClient");

    @TempDir
    private Path dir;

    private static SystemModel system() {
        final List<Operation> endpoints = List.of(new Operation("get", "Order", List.of(),
            new HttpEndpoint("GET", "/orders", "/{id}")), new Operation("page", "String", List.of(),
                new HttpEndpoint("GET", "/orders", "/view", true)));
        final ApplicationParticipant order = new ApplicationParticipant("order", null, List.of(
            new OfferedInterface("order", REST, REST, endpoints, InterfaceKind.REST),
            new OfferedInterface("order", WEB, WEB, List.of(new Operation("home", "String", List.of(),
                new HttpEndpoint("GET", "", "/", true))), InterfaceKind.WEB)),
            List.of(new UsedInterface("order", CLIENT, CLIENT, null, null, null, "AuditClient")), null, null, null,
            List.of(new MessageChannel("orders|placed", Technology.KAFKA, Flow.OUT, REST, "place"),
                new MessageChannel(null, Technology.JMS, Flow.OUT, REST, "forward")),
            new DatabaseUse(new TreeSet<>(Set.of(Access.JPA)), List.of(TypeRef.of("com.example.order.Row"))));
        final ApplicationParticipant billing = new ApplicationParticipant("billing", null, null, null, null, null,
            null, List.of(new MessageChannel("orders|placed", Technology.KAFKA, Flow.IN, REST, "on")), null);
        final List<SystemParticipant> participants = List.of(order, billing,
            new ExternalParticipant(new ExternalSystem("order database", ExternalSystem.Kind.DATABASE, "JPA")),
            new ExternalParticipant(new ExternalSystem("ledger", ExternalSystem.Kind.DATABASE, "shared")),
            new ExternalParticipant(new ExternalSystem("AuditClient", ExternalSystem.Kind.PARTNER,
                "target unknown")));
        return new SystemModel(participants, List.of(new InterfaceRelation(new End("order", CLIENT),
            new End("AuditClient", null), new InterfaceRelation.Derived(List.of()))), null,
            List.of(SystemFinding.of(Category.TARGET_UNKNOWN, "order", CLIENT.qualifiedName(), "unknown target"),
                SystemFinding.of(Category.CHANNEL_UNNAMED, "order", REST.qualifiedName() + "#forward", "no name")),
            null, List.of(new ChannelRelation("order", "billing", "orders|placed", Technology.KAFKA)));
    }

    @Test
    @DisplayName("draws web user interfaces, databases and channels in the component diagram only")
    void shouldDrawNewElements() throws IOException {
        new SystemDiagramAdapter().write(system(), settings("en"));

        final String nomnoml = read("system-components.nomnoml");
        assertThat(nomnoml).contains("[order] - [<lollipop> PagesController (web)]",
            "[<database> order database]", "[order] JPA -> [order database]", "[<pipe> orders_placed]",
            "[order] -> [<pipe> orders_placed]", "[<pipe> orders_placed] -> [billing]",
            "[<database> database (found in the code: kind of access on the connection)]",
            "(web) — web user interface", "message channel: sender -> channel -> receiver");
        final String plantUml = read("system-components.puml");
        assertThat(plantUml).contains("database \"order database\" as", "queue \"orders|placed\" as q1",
            "interface \"PagesController (web)\"", " : JPA");
        final String map = read("system-context-map.nomnoml");
        assertThat(map).doesNotContain("order database").contains("[<database> ledger]");
        assertThat(read("system-context-map.puml")).doesNotContain("order database")
            .contains("<<database>>");
    }

    @Test
    @DisplayName("lists endpoints, channels, databases and open cases in the report")
    void shouldReportNewElements() throws IOException {
        final String report = Files.readString(new SystemReportAdapter().write(system(), settings("de")),
            StandardCharsets.UTF_8);

        assertThat(report).contains("Angebotene HTTP-Schnittstellen", "GET /orders/{id}", "GET /orders/view (web)",
            "Nachrichtenkanäle", "orders|placed", "(ohne Namen)", "sendet", "empfängt", "Datenbanken",
            "order database", "JPA", "Offen", "unknown target", "no name");
    }

    @Test
    @DisplayName("leaves the new sections out of a system without them")
    void shouldLeaveOutNewSections() throws IOException {
        final String report = Files.readString(new SystemReportAdapter().write(new SystemModel(List.of(
            new ApplicationParticipant("order", null, null, null)), null, null, null), settings("en")),
            StandardCharsets.UTF_8);

        assertThat(report).doesNotContain("Offered HTTP interfaces", "Message channels", "Databases", ">Open<");
    }

    private String read(final String name) throws IOException {
        return Files.readString(dir.resolve("system").resolve(name), StandardCharsets.UTF_8);
    }

    private SystemSettings settings(final String language) {
        return new SystemSettings(dir.resolve("system"), false, language, false);
    }
}
