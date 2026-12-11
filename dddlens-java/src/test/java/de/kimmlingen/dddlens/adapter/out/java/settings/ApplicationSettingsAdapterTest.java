package de.kimmlingen.dddlens.adapter.out.java.settings;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ApplicationSettingsAdapter")
class ApplicationSettingsAdapterTest {

    private final ApplicationSettingsAdapter adapter = new ApplicationSettingsAdapter();

    @TempDir
    private Path folder;

    @Test
    @DisplayName("reads values per profile from Quarkus YAML with profile blocks and an environment variable")
    void shouldReadQuarkusYamlWithProfiles() throws IOException {
        Files.writeString(folder.resolve("application.yaml"), """
            events:
              artemis:
                address: ${EVENTS_ADDRESS:}
                routing: ANYCAST
            "%dev":
              events:
                artemis:
                  address: events
            "%test":
              events:
                artemis:
                  address: events
            """, StandardCharsets.UTF_8);

        final Map<String, ConfigurationValue> values = read(folder);

        assertThat(values.get("events.artemis.address").values()).containsExactly(Map.entry("", "${EVENTS_ADDRESS}"),
            Map.entry("dev", "events"), Map.entry("test", "events"));
        assertThat(values.get("events.artemis.address").fixedValues()).containsExactly("events");
        assertThat(values.get("events.artemis.routing").values()).containsExactly(Map.entry("", "ANYCAST"));
    }

    @Test
    @DisplayName("reads properties with profile keys and resolves references to other keys")
    void shouldReadPropertiesAndResolveReferences() throws IOException {
        Files.writeString(folder.resolve("application.properties"), """
            topic.base=orders
            orders.topic=${topic.base}.placed
            %prod.orders.topic=${ORDERS_TOPIC}
            """, StandardCharsets.UTF_8);

        final Map<String, ConfigurationValue> values = read(folder);

        assertThat(values.get("orders.topic").values()).containsExactly(Map.entry("", "orders.placed"),
            Map.entry("prod", "${ORDERS_TOPIC}"));
    }

    @Test
    @DisplayName("reads profile files and Spring documents with a profile")
    void shouldReadProfileFilesAndSpringDocuments() throws IOException {
        Files.writeString(folder.resolve("application.yml"), """
            billing:
              queue: billing
            ---
            spring:
              config:
                activate:
                  on-profile: cloud
            billing:
              queue: billing-cloud
            """, StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("application-local.properties"), "billing.queue=billing-local\n",
            StandardCharsets.UTF_8);

        final Map<String, ConfigurationValue> values = read(folder);

        assertThat(values.get("billing.queue").values()).containsExactly(Map.entry("", "billing"),
            Map.entry("cloud", "billing-cloud"), Map.entry("local", "billing-local"));
        assertThat(values).doesNotContainKey("spring.config.activate.on-profile");
    }

    @Test
    @DisplayName("reads configuration files from an archive and skips broken files")
    void shouldReadArchivesAndSkipBrokenFiles() throws IOException {
        final Path jar = folder.resolve("app.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("application.properties"));
            zip.write("partner.url=http://partner\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("config/application.properties"));
            zip.write("ignored=true\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        final Path broken = Files.createDirectory(folder.resolve("broken"));
        Files.writeString(broken.resolve("application.yaml"), "a: [unclosed", StandardCharsets.UTF_8);

        final Map<String, ConfigurationValue> values = adapter.read(new AnalysisInput(List.of(broken, jar),
            List.of(), null));

        assertThat(values).containsOnlyKeys("partner.url");
    }

    @Test
    @DisplayName("finds nothing without configuration files")
    void shouldFindNothingWithoutFiles() {
        assertThat(read(folder)).isEmpty();
    }

    @Test
    @DisplayName("reads the files of an entry once and again after a change")
    void shouldReadAgainAfterAChange() throws IOException {
        final Path file = folder.resolve("application.properties");
        Files.writeString(file, "orders.topic=orders\n", StandardCharsets.UTF_8);

        assertThat(read(folder).get("orders.topic").values()).containsEntry("", "orders");
        assertThat(new ApplicationSettingsAdapter().read(new AnalysisInput(List.of(folder), List.of()))
            .get("orders.topic").values()).containsEntry("", "orders");

        Files.writeString(file, "orders.topic=orders.placed\n", StandardCharsets.UTF_8);
        Files.setLastModifiedTime(file, FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 2000));

        assertThat(read(folder).get("orders.topic").values()).containsEntry("", "orders.placed");
    }

    private Map<String, ConfigurationValue> read(final Path entry) {
        return adapter.read(new AnalysisInput(List.of(entry), List.of(), null));
    }
}
