package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.rolemodel.port.in.BuildModelResult;
import de.kimmlingen.dddlens.application.workspace.port.in.RunWorkspaceCommand;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Events and AsyncAPI at the examples {@code events-*}: channels named by the configuration, the distribution of
 * Artemis addresses, SmallRye Reactive Messaging and events handed over through tables to the channel.
 */
@DisplayName("Events and AsyncAPI")
class EventsAcceptanceTest {

    @Test
    @DisplayName("reads the keys of the channels from the code and their values per profile from the files")
    void shouldReadTheConfiguredChannels() {
        final BuildModelResult result = Examples.buildModel("events-config");

        assertThat(texts(result)).containsExactlyInAnyOrder(
            "jms out shipments.queue {=shipments, dev=dev.shipments, prod=${SHIPMENTS_QUEUE}}",
            "kafka out invoices.topic {=invoices, dev=dev.invoices}",
            "kafka in payments.topic {=billing.payments}",
            "jms in returns.queue {=returns}");
    }

    @Test
    @DisplayName("reads the keys the code reads with default and place, and the placeholders of application.yaml")
    void shouldReadTheKeysTheCodeReads() {
        final BuildModelResult result = Examples.buildModel("events-config");

        assertThat(result.model().adapters().configuration()).extracting(read -> read.key() + " "
            + read.codeDefault() + " " + read.readers().stream().map(ConfigurationRead.Reader::label).toList())
            .contains(
                "carrier.timeout 5s [CarrierClient.timeout]",
                "carrier.url null [CarrierClient.<init>(url)]",
                "tracking.endpoint https://tracking.example.com [CarrierClient.tracking]",
                "shipping.carrier null [ShippingSettings.carrier()]",
                "shipping.attempts 3 [ShippingSettings.maxAttempts()]",
                "invoices.topic null [NotificationsAdapter.topic]");
        assertThat(result.model().adapters().configuration()).filteredOn(read -> read.key().equals("carrier.url"))
            .singleElement().satisfies(read -> assertThat(read.setting().values())
                .containsEntry("", "${CARRIER_URL}"));
    }

    @Test
    @DisplayName("lists the channels with key, values per profile and basis in the report")
    void shouldReportTheChannels() throws IOException {
        final JsonNode system = run("events-config");

        assertThat(relations(system)).containsExactly("shipping -> carrier jms Shipping events#shipments");
        final Path output = output("events-config", "shipping");
        assertThat(Files.readString(output.resolve("report.md"), StandardCharsets.UTF_8)).contains(
            "## Channels", "prod: `${SHIPMENTS_QUEUE}` (environment variable)");
        GoldenFiles.assertMatches(output, "events/config", Set.of(".md"));
    }

    @Test
    @DisplayName("reads the channels of SmallRye with addresses and connectors, without the inner channel")
    void shouldReadSmallRye() {
        final BuildModelResult result = Examples.buildModel("events-smallrye");

        assertThat(texts(result)).containsExactlyInAnyOrder(
            "kafka in payments {=billing.payments}",
            "kafka in prices {=prices}",
            "kafka out priced {=catalog.priced}",
            "amqp out orders {=shop.orders, dev=dev.shop.orders}",
            "jms out audit {=audit}");
    }

    @Test
    @DisplayName("connects the sender with the receiver of an ANYCAST address")
    void shouldConnectAnycast() throws IOException {
        final JsonNode system = run("events-artemis-anycast");

        assertThat(relations(system)).containsExactly("stock -> warehouse jms Stock events#stockEvents");
        assertThat(system.path("findings")).isEmpty();
    }

    @Test
    @DisplayName("connects the sender with the subscription of a MULTICAST address, contract in AsyncAPI 2.6")
    void shouldConnectMulticast() throws IOException {
        final JsonNode system = run("events-artemis-multicast");

        assertThat(relations(system)).containsExactly("stock -> warehouse jms Stock events#stock.events");
        assertThat(system.path("findings")).isEmpty();
    }

    @Test
    @DisplayName("reports a sender to one receiver whose receiver reads a subscription, contract over several files")
    void shouldReportTheMismatch() throws IOException {
        final JsonNode system = run("events-artemis-mismatch");

        assertThat(relations(system)).containsExactly("stock -> warehouse jms Stock events#stockEvents");
        assertThat(system.path("findings").findValuesAsText("category"))
            .containsExactly("distribution-incompatible");
        assertThat(system.path("contractChannels").toString()).contains("StockChanged");
    }

    @Test
    @DisplayName("follows the events from the trigger through checkpoint and outbox to the channel")
    void shouldFollowTheOutbox() throws IOException {
        final JsonNode system = run("events-outbox");

        assertThat(relations(system)).containsExactly("customers -> crm jms Customer events#customerEvents");
        final JsonNode model = new ObjectMapper().readTree(output("events-outbox", "customers")
            .resolve("model.json").toFile());
        assertThat(model.path("handoverPaths").toString()).contains("customer_checkpoint", "outbox",
            "RenameCustomer", "ReconcileChanges", "DispatchEvents", "CustomerRenamed")
            .doesNotContain("\"customer\"");
    }

    private static List<String> relations(final JsonNode system) {
        final List<String> result = new ArrayList<>();
        system.path("channelRelations").forEach(relation -> result.add(relation.path("from").asText() + " -> "
            + relation.path("to").asText() + " " + relation.path("technology").asText() + " "
            + relation.path("contractChannel").asText()));
        return result;
    }

    private static List<String> texts(final BuildModelResult result) {
        return result.model().adapters().channels().stream().map(EventsAcceptanceTest::text).toList();
    }

    private static String text(final MessageChannel channel) {
        return channel.technology().label() + " " + channel.flow().label() + " " + channel.name() + " "
            + (channel.configuration() == null ? "-" : channel.configuration().values().entrySet().stream()
                .map(entry -> entry.getKey() + "=" + entry.getValue()).collect(Collectors.joining(", ", "{", "}")));
    }

    /**
     * Runs the workspace file of an example from a copy in the output of the tests, so that nothing is written into
     * the example; configuration and contracts stay those of the example.
     */
    private static JsonNode run(final String example) throws IOException {
        final Path folder = Examples.classes(example).getParent().getParent().toAbsolutePath().normalize();
        final String base = folder.toString().replace('\\', '/') + "/";
        final Path workspace = Examples.output("events/" + example).resolve("dddlens-workspace.yaml");
        Files.createDirectories(workspace.getParent());
        Files.writeString(workspace, Files.readString(folder.resolve("dddlens-workspace.yaml"), StandardCharsets.UTF_8)
            .replace("config: dddlens.yaml", "config: " + base + "dddlens.yaml")
            .replace("- contracts/", "- " + base + "contracts/"), StandardCharsets.UTF_8);
        final WorkspaceResult result = new DddlensRunner(new ExampleArtifactResolution(
            artifact -> Examples.classes(artifact.replaceFirst("^example-", "")))).runWorkspace()
            .execute(new RunWorkspaceCommand(workspace, null, null, null));
        assertThat(result.successful()).as(result.toString()).isTrue();
        return new ObjectMapper().readTree(workspace.resolveSibling("target/system/system.json").toFile());
    }

    private static Path output(final String example, final String application) {
        return Examples.output("events/" + example).resolve("target").resolve(application);
    }
}
