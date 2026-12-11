package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.rolemodel.model.ModulePom;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("MavenModulePomAdapter")
class MavenModulePomAdapterTest {

    private static final String DOMAIN = """
        <project>
            <parent>
                <groupId>com.example</groupId>
                <artifactId>shop</artifactId>
                <version>1.0</version>
            </parent>
            <artifactId>shop-domain</artifactId>
            <properties><lib.group>org.jmolecules</lib.group></properties>
            <dependencies>
                <dependency>
                    <groupId>${project.groupId}</groupId>
                    <artifactId>shop-kernel</artifactId>
                    <version>${project.version}</version>
                </dependency>
                <dependency><groupId>${lib.group}</groupId><artifactId>jmolecules-ddd</artifactId></dependency>
                <dependency>
                    <groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope>
                </dependency>
                <dependency>
                    <groupId>com.example</groupId><artifactId>shop-bom</artifactId><scope>import</scope>
                </dependency>
                <dependency><groupId>org.slf4j</groupId><artifactId>slf4j-api</artifactId><scope>provided</scope>
                </dependency>
            </dependencies>
        </project>
        """;

    private final MavenModulePomAdapter adapter = new MavenModulePomAdapter();

    @TempDir
    private Path folder;

    @Test
    @DisplayName("reads the POM of a module folder with group from the parent, properties and without test scope")
    void shouldReadThePomOfAModuleFolder() throws IOException {
        final Path module = folder.resolve("shop-domain");
        final Path classes = Files.createDirectories(module.resolve("target/classes"));
        Files.writeString(module.resolve("pom.xml"), DOMAIN, StandardCharsets.UTF_8);

        final Map<String, ModulePom> poms = adapter.read(List.of(classes.toString()));

        final ModulePom pom = poms.get(classes.toString());
        assertThat(pom.coordinate()).isEqualTo("com.example:shop-domain");
        assertThat(pom.dependencies()).extracting(ModulePom.Dependency::coordinate, ModulePom.Dependency::scope)
            .containsExactly(tuple("com.example:shop-kernel", "compile"),
                tuple("org.jmolecules:jmolecules-ddd", "compile"),
                tuple("org.slf4j:slf4j-api", "provided"));
    }

    @Test
    @DisplayName("reads the POM next to an archive, otherwise the one inside it")
    void shouldReadThePomOfAnArchive() throws IOException {
        final Path beside = folder.resolve("shop-domain-1.0.jar");
        Files.write(beside, new byte[0]);
        Files.writeString(folder.resolve("shop-domain-1.0.pom"), DOMAIN, StandardCharsets.UTF_8);
        final Path inside = folder.resolve("shop-web-1.0.jar");
        try (OutputStream out = Files.newOutputStream(inside); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("META-INF/maven/com.example/shop-web/pom.xml"));
            zip.write("""
                <project><groupId>com.example</groupId><artifactId>shop-web</artifactId></project>
                """.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }

        final Map<String, ModulePom> poms = adapter.read(List.of(beside.toString(), inside.toString()));

        assertThat(poms.get(beside.toString()).artifactId()).isEqualTo("shop-domain");
        assertThat(poms.get(inside.toString()).coordinate()).isEqualTo("com.example:shop-web");
    }

    private static String aggregator(final String artifactId, final String... modules) {
        final StringBuilder list = new StringBuilder();
        for (final String module : modules) {
            list.append("<module>").append(module).append("</module>");
        }
        return "<project><groupId>com.example</groupId><artifactId>" + artifactId
            + "</artifactId><packaging>pom</packaging><modules>" + list + "</modules></project>";
    }

    @Test
    @DisplayName("reads the aggregating POMs above a module folder, the nearest first, until one does not name it")
    void shouldReadTheAggregatingPoms() throws IOException {
        final Path project = Files.createDirectories(folder.resolve("shop"));
        Files.writeString(folder.resolve("pom.xml"), aggregator("outside", "other"), StandardCharsets.UTF_8);
        Files.writeString(project.resolve("pom.xml"), aggregator("shop", "catalog", "billing"),
            StandardCharsets.UTF_8);
        Files.createDirectories(project.resolve("catalog"));
        Files.writeString(project.resolve("catalog/pom.xml"), aggregator("catalog-modules", "domain/pom.xml"),
            StandardCharsets.UTF_8);
        final Path module = project.resolve("catalog/domain");
        final Path classes = Files.createDirectories(module.resolve("target/classes"));
        Files.writeString(module.resolve("pom.xml"), DOMAIN, StandardCharsets.UTF_8);

        assertThat(adapter.read(List.of(classes.toString())).get(classes.toString()).aggregators())
            .containsExactly("catalog-modules", "shop");
        assertThat(MavenModulePomAdapter.aggregators(folder.resolve("nowhere"))).isEmpty();
    }

    @Test
    @DisplayName("reads the aggregating POMs above the folder of the module named next to a compiled copy")
    void shouldReadTheAggregatingPomsOfACompiledCopy() throws IOException {
        final Path project = Files.createDirectories(folder.resolve("shop"));
        Files.writeString(project.resolve("pom.xml"), aggregator("shop", "billing"), StandardCharsets.UTF_8);
        Files.createDirectories(project.resolve("billing"));
        final Path copy = folder.resolve("work/billing");
        final Path classes = Files.createDirectories(copy.resolve("target/classes"));
        Files.writeString(copy.resolve("pom.xml"), DOMAIN, StandardCharsets.UTF_8);
        Files.writeString(copy.resolve(MavenModulePomAdapter.MODULE_DIRECTORY_FILE), project.resolve("billing")
            .toString(), StandardCharsets.UTF_8);
        final Path jar = folder.resolve("work/shop-domain-1.0.jar");
        Files.write(jar, new byte[0]);
        Files.writeString(folder.resolve("work/shop-domain-1.0.pom"), DOMAIN, StandardCharsets.UTF_8);

        final Map<String, ModulePom> poms = adapter.read(List.of(classes.toString(), jar.toString()));

        assertThat(poms.get(classes.toString()).aggregators()).containsExactly("shop");
        assertThat(poms.get(jar.toString()).aggregators()).isEmpty();
    }

    @Test
    @DisplayName("leaves out entries without a readable POM")
    void shouldLeaveOutEntriesWithoutPom() throws IOException {
        final Path classes = Files.createDirectories(folder.resolve("plain/classes"));
        final Path broken = Files.createDirectories(folder.resolve("broken/target/classes"));
        Files.writeString(folder.resolve("broken/pom.xml"), "<project><", StandardCharsets.UTF_8);
        final Path dtd = Files.createDirectories(folder.resolve("dtd/target/classes"));
        Files.writeString(folder.resolve("dtd/pom.xml"), "<!DOCTYPE project [<!ENTITY x \"y\">]><project/>",
            StandardCharsets.UTF_8);
        final Path noArtifact = Files.createDirectories(folder.resolve("bare/target/classes"));
        Files.writeString(folder.resolve("bare/pom.xml"), "<project/>", StandardCharsets.UTF_8);

        assertThat(adapter.read(Arrays.asList(classes.toString(), broken.toString(), dtd.toString(),
            noArtifact.toString(), folder.resolve("missing.jar").toString(), "", null))).isEmpty();
    }
}
