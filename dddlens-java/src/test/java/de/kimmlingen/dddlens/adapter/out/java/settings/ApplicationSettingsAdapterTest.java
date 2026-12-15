package de.kimmlingen.dddlens.adapter.out.java.settings;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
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
        assertThat(values.get("events.artemis.address").places()).containsExactly(
            Map.entry("", "application.yaml:3"), Map.entry("dev", "application.yaml:8"),
            Map.entry("test", "application.yaml:12"));
    }

    @Test
    @DisplayName("names a file by its path in the sources of the module of its classes, else the one of that name")
    void shouldNameTheFileByItsPathInTheSources() throws IOException {
        final Path module = folder.resolve("orders");
        final Path classes = Files.createDirectories(module.resolve("target/classes"));
        final Path resources = Files.createDirectories(module.resolve("src/main/resources"));
        Files.writeString(classes.resolve("application.yaml"), "orders:\n  queue: ${QUEUE:orders}\n",
            StandardCharsets.UTF_8);
        Files.copy(classes.resolve("application.yaml"), resources.resolve("application.yaml"));
        final Path built = Files.createDirectories(folder.resolve("elsewhere"));
        Files.createDirectories(folder.resolve("other/src/main/resources"));
        Files.writeString(folder.resolve("other/src/main/resources/application-dev.yaml"), "a: b\n",
            StandardCharsets.UTF_8);
        Files.createDirectories(folder.resolve("orders/node_modules/x/src/main/resources"));
        Files.writeString(folder.resolve("orders/node_modules/x/src/main/resources/application-dev.yaml"), "a: c\n",
            StandardCharsets.UTF_8);

        final Map<String, ConfigurationValue> values = adapter.read(new AnalysisInput(List.of(classes), List.of(),
            new Provenance("orders", null, null)
                .withSources(null, folder)));

        // the line with the placeholder and its default, in the module of the classes
        assertThat(values.get("orders.queue").places()).containsExactly(Map.entry("",
            "orders/src/main/resources/application.yaml:2"));
        // classes built outside the sources: the one file of that name, not one of a folder without modules
        assertThat(ApplicationSettingsAdapter.located(built, "application-dev.yaml:1", folder))
            .isEqualTo("other/src/main/resources/application-dev.yaml:1");
        // without the sources or without a file of that name the place stays as it was
        assertThat(ApplicationSettingsAdapter.located(classes, "application.yaml:2", null))
            .isEqualTo("application.yaml:2");
        assertThat(ApplicationSettingsAdapter.located(built, "application-test.yaml:1", folder))
            .isEqualTo("application-test.yaml:1");
    }

    @Test
    @DisplayName("names the file of the right module when several modules have a file of that name")
    void shouldNameTheFileOfTheRightModule() throws IOException {
        final Path repository = Files.createDirectories(folder.resolve("repository"));
        final Path orders = Files.createDirectories(repository.resolve("orders/src/main/resources"));
        final Path tools = Files.createDirectories(repository.resolve("tools/src/main/resources"));
        Files.writeString(orders.resolve("application.yaml"), "orders:\n  queue: orders\n", StandardCharsets.UTF_8);
        Files.writeString(tools.resolve("application.yaml"), "tools:\n  port: 8081\n", StandardCharsets.UTF_8);
        // sources compiled by dddlens outside the repository: the folder of the module is named next to the classes
        final Path compiled = Files.createDirectories(folder.resolve("work/orders/target/classes"));
        Files.copy(orders.resolve("application.yaml"), compiled.resolve("application.yaml"));
        Files.writeString(folder.resolve("work/orders/dddlens-module-directory.txt"),
            repository.resolve("orders").toString(), StandardCharsets.UTF_8);
        // an archive of the module: the file with the same content, line endings aside
        final Path jar = folder.resolve("tools-1.0.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("application.yaml"));
            zip.write("tools:\r\n  port: 8081\r\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        final Path other = folder.resolve("other-1.0.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(other))) {
            zip.putNextEntry(new ZipEntry("application.yaml"));
            zip.write("other: true\n".getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        final Map<String, ConfigurationValue> values = adapter.read(new AnalysisInput(List.of(compiled, jar),
            List.of(), new Provenance("orders", null, null).withSources(null, repository)));

        assertThat(values.get("orders.queue").places()).containsExactly(Map.entry("",
            "orders/src/main/resources/application.yaml:2"));
        assertThat(values.get("tools.port").places()).containsExactly(Map.entry("",
            "tools/src/main/resources/application.yaml:2"));
        // an archive whose file is none of the sources keeps the name of the file
        assertThat(ApplicationSettingsAdapter.located(other, "application.yaml:1", repository))
            .isEqualTo("application.yaml:1");
        // a module named outside the repository is no source of it
        final Path outside = Files.createDirectories(folder.resolve("elsewhere/target/classes"));
        Files.copy(orders.resolve("application.yaml"), outside.resolve("application.yaml"));
        Files.writeString(folder.resolve("elsewhere/dddlens-module-directory.txt"), folder.resolve("nowhere")
            .toString(), StandardCharsets.UTF_8);
        assertThat(ApplicationSettingsAdapter.located(outside, "application.yaml:2", repository))
            .isEqualTo("orders/src/main/resources/application.yaml:2");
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
        assertThat(values.get("orders.topic").places()).containsExactly(Map.entry("", "application.properties:2"),
            Map.entry("prod", "application.properties:3"));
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
        // each document of the YAML file has its own lines; a profile file names its own file
        assertThat(values.get("billing.queue").places()).containsExactly(Map.entry("", "application.yml:2"),
            Map.entry("cloud", "application.yml:9"), Map.entry("local", "application-local.properties:1"));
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
