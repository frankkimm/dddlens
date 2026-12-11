package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Flow;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.OfferedInterface;
import de.kimmlingen.dddlens.domain.system.SystemModel;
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

@DisplayName("System export with the interfaces found in the code")
class SystemExportInterfacesTest {

    private static final TypeRef CONTROLLER = TypeRef.of("com.example.web.OrdersController");
    private static final TypeRef CLIENT = TypeRef.of("com.example.client.RoutingClient");

    @TempDir
    private Path dir;

    private static SystemModel system() {
        final ApplicationParticipant order = new ApplicationParticipant("order", null, List.of(
            new OfferedInterface("order", CONTROLLER, CONTROLLER, List.of(new Operation("view", "String", List.of(),
                new HttpEndpoint("GET", "/orders", "", true))), InterfaceKind.WEB)),
            List.of(new UsedInterface("order", CLIENT, CLIENT, null, null, "http://routing/r", "RoutingClient")),
            null, null, null, List.of(new MessageChannel("placed", new Technology("KAFKA"), Flow.OUT, CONTROLLER, null)),
            new DatabaseUse(new TreeSet<>(Set.of(new Access("SPRING_DATA", "Spring Data", 20), new Access("JPA", "JPA", 10))), List.of(CONTROLLER)));
        return new SystemModel(List.of(order, new ApplicationParticipant("billing", null, null, null),
            new ExternalParticipant(new ExternalSystem("order database", ExternalSystem.Kind.DATABASE, null))),
            null, null, null, null, List.of(new ChannelRelation("order", "billing", "placed", new Technology("KAFKA"))));
    }

    @Test
    @DisplayName("adds kinds, targets, channels and the database without changing the format version")
    void shouldExportNewFields() throws IOException {
        final Path file = new SystemExportAdapter().write(system(), new SystemSettings(dir, false, null, false));
        final JsonNode root = new ObjectMapper().readTree(file.toFile());

        assertThat(root.path("formatVersion").asInt()).isEqualTo(1);
        final JsonNode order = root.path("participants").get(1);
        assertThat(order.path("offered").get(0).path("kind").asText()).isEqualTo("web");
        assertThat(order.path("offered").get(0).path("operations").get(0).path("http").path("page").asBoolean())
            .isTrue();
        assertThat(order.path("clients").get(0).path("target").asText()).isEqualTo("http://routing/r");
        assertThat(order.path("clients").get(0).path("name").asText()).isEqualTo("RoutingClient");
        assertThat(order.path("channels").get(0).toString()).isEqualTo("{\"name\":\"placed\",\"technology\":"
            + "\"kafka\",\"direction\":\"out\",\"adapter\":\"com.example.web.OrdersController\"}");
        assertThat(order.path("database").path("name").asText()).isEqualTo("order database");
        assertThat(order.path("database").path("access").toString()).isEqualTo("[\"jpa\",\"spring-data\"]");
        assertThat(root.path("participants").get(2).path("kind").asText()).isEqualTo("database");
        assertThat(root.path("channelRelations").get(0).path("channel").asText()).isEqualTo("placed");
        assertThat(root.path("participants").get(0).has("channels")).isFalse();
        assertThat(root.path("participants").get(0).has("database")).isFalse();
    }

    @Test
    @DisplayName("reads the new form of the export like the old one")
    void shouldReadNewExport() throws IOException {
        final Path file = new SystemExportAdapter().write(system(), new SystemSettings(dir, false, null, false));

        final ExportedSystem read = new SystemExportReaderAdapter().read(Files.readString(file,
            StandardCharsets.UTF_8), "new");

        assertThat(read.participants()).extracting(ExportedSystem.Participant::name)
            .containsExactly("billing", "order", "order database");
        assertThat(read.participants()).extracting(ExportedSystem.Participant::describe)
            .contains("external, database");
    }
}
