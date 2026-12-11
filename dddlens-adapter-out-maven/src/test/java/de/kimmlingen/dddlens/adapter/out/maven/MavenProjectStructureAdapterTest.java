package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Reads projects against a local repository built in the test, offline, with a settings file of its own.
 */
@DisplayName("MavenProjectStructureAdapter")
class MavenProjectStructureAdapterTest {

    private static final String GROUP = "com.example.test";

    private final MavenProjectStructureAdapter adapter = new MavenProjectStructureAdapter();

    @TempDir
    private Path dir;

    private Path repository;

    private RepositorySettings settings;

    @BeforeEach
    void createRepository() throws IOException {
        repository = dir.resolve("repo");
        pom("corp-parent", "3", "pom", "", """
            <properties>
              <maven.compiler.release>17</maven.compiler.release>
              <project.build.sourceEncoding>ISO-8859-1</project.build.sourceEncoding>
            </properties>
            """);
        pom("lib-bom", "1", "pom", "", """
            <dependencyManagement><dependencies>
              <dependency><groupId>%s</groupId><artifactId>lib</artifactId><version>1.0</version></dependency>
            </dependencies></dependencyManagement>
            """.formatted(GROUP));
        artifact("lib", "1.0", dependency("util", "1.0", "runtime"));
        artifact("util", "1.0", "");
        artifact("testlib", "1.0", "");
        artifact("stale-lib", "1.0", "");
        artifact("shop-domain", "2.0", dependency("stale-lib", "1.0", "compile"));
        final Path settingsFile = Files.writeString(dir.resolve("settings.xml"), """
            <settings>
              <offline>true</offline>
            </settings>
            """, StandardCharsets.UTF_8);
        settings = new RepositorySettings(repository, settingsFile);
    }

    @Test
    @DisplayName("reads modules, folders, level and encoding from the effective models and resolves the dependencies")
    void shouldReadMultiModuleProject() throws IOException {
        final Path project = shop();

        final ProjectStructure structure = adapter.read(project, settings);

        assertThat(structure.root()).isEqualTo(project.toAbsolutePath().normalize());
        assertThat(structure.modules()).extracting(module -> module.coordinate().toString())
            .containsExactly(GROUP + ":shop:2.0", GROUP + ":shop-domain:2.0", GROUP + ":shop-app:2.0");
        final ProjectModule domain = structure.modules().get(1);
        assertThat(domain.sourceRoots()).containsExactly(project.resolve("domain/src/main/java"),
            project.resolve("domain/src/generated/java"));
        assertThat(domain.resourceRoots()).containsExactly(project.resolve("domain/src/main/resources"));
        assertThat(domain.outputDirectory()).isEqualTo(project.resolve("domain/target/classes"));
        assertThat(domain.release()).isEqualTo("17");
        assertThat(domain.encoding()).isEqualTo("ISO-8859-1");
        assertThat(structure.modules().get(2).release()).isEqualTo("21");
        assertThat(structure.analysableModules()).extracting(module -> module.coordinate().artifactId())
            .containsExactly("shop-domain", "shop-app");
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactlyInAnyOrder("lib-1.0.jar", "util-1.0.jar");
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("never takes a module of the project from the repository")
    void shouldNotResolveProjectModulesFromRepository() throws IOException {
        final ProjectStructure structure = adapter.read(shop(), settings);

        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .doesNotContain("shop-domain-2.0.jar", "stale-lib-1.0.jar");
    }

    @Test
    @DisplayName("names dependencies that cannot be resolved instead of failing")
    void shouldNameUnresolvedDependencies() throws IOException {
        final Path project = dir.resolve("single");
        write(project.resolve("pom.xml"), project("single", "1.0", "jar", "",
            dependency("lib", "1.0", "compile") + dependency("missing", "9.9", "compile")));

        final ProjectStructure structure = adapter.read(project, settings);

        assertThat(structure.unresolved()).anySatisfy(coordinate -> assertThat(coordinate).contains("missing"));
        assertThat(structure.modules()).hasSize(1);
        assertThat(structure.modules().getFirst().release()).isNull();
        assertThat(structure.modules().getFirst().analysable()).isFalse();
    }

    @Test
    @DisplayName("takes the level from the compiler plugin when no property names it")
    void shouldReadLevelFromCompilerPlugin() throws IOException {
        final Path project = dir.resolve("plugin");
        write(project.resolve("pom.xml"), project("plugin", "1.0", "jar", """
            <build><pluginManagement><plugins><plugin>
              <groupId>org.apache.maven.plugins</groupId><artifactId>maven-compiler-plugin</artifactId>
              <configuration><source>11</source></configuration>
            </plugin></plugins></pluginManagement></build>
            """, ""));

        assertThat(adapter.read(project, settings).modules().getFirst().release()).isEqualTo("11");
    }

    @Test
    @DisplayName("rejects a folder without POM and without Gradle build, and reads a Gradle build")
    void shouldRejectFoldersWithoutPom() throws IOException {
        final Path empty = Files.createDirectories(dir.resolve("empty"));
        final Path gradle = Files.createDirectories(dir.resolve("gradle"));
        Files.writeString(gradle.resolve("build.gradle"), "plugins { id 'java' }");

        assertThatThrownBy(() -> adapter.read(empty, settings)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-011").hasMessageContaining("neither a pom.xml nor a Gradle build");
        assertThat(adapter.read(gradle, settings).modules()).extracting(module -> module.coordinate().artifactId())
            .containsExactly("gradle");
    }

    @Test
    @DisplayName("fails with its own code when the parent POM cannot be resolved")
    void shouldFailOnUnresolvableParent() throws IOException {
        final Path project = dir.resolve("orphan");
        write(project.resolve("pom.xml"), """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <parent><groupId>%s</groupId><artifactId>unknown-parent</artifactId><version>1</version>
                <relativePath/></parent>
              <artifactId>orphan</artifactId>
            </project>
            """.formatted(GROUP));

        assertThatThrownBy(() -> adapter.read(project, settings)).isInstanceOf(DddlensException.class)
            .hasMessageContaining("DDDLENS-011").hasMessageContaining("orphan");
    }

    private Path shop() throws IOException {
        final Path project = dir.resolve("shop");
        write(project.resolve("pom.xml"), """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <parent><groupId>%1$s</groupId><artifactId>corp-parent</artifactId><version>3</version>
                <relativePath/></parent>
              <artifactId>shop</artifactId>
              <version>${revision}</version>
              <packaging>pom</packaging>
              <properties><revision>2.0</revision></properties>
              <modules><module>domain</module><module>app</module></modules>
              <dependencyManagement><dependencies>
                <dependency><groupId>%1$s</groupId><artifactId>lib-bom</artifactId><version>1</version>
                  <type>pom</type><scope>import</scope></dependency>
              </dependencies></dependencyManagement>
            </project>
            """.formatted(GROUP));
        write(project.resolve("domain/pom.xml"), module("shop-domain", """
            <build>
              <resources>
                <resource><directory>src/main/resources</directory></resource>
                <resource><directory>${project.basedir}</directory><includes><include>LICENSE</include></includes>
                </resource>
              </resources>
              <plugins><plugin>
              <groupId>org.codehaus.mojo</groupId><artifactId>build-helper-maven-plugin</artifactId>
              <executions><execution><goals><goal>add-source</goal></goals>
                <configuration><sources><source>src/generated/java</source><source>src/absent</source></sources>
                </configuration></execution></executions>
            </plugin></plugins></build>
            """, dependency("testlib", "1.0", "test")));
        write(project.resolve("domain/src/main/java/demo/Order.java"), "package demo; public class Order {}");
        write(project.resolve("domain/src/generated/java/demo/Gen.java"), "package demo; public class Gen {}");
        write(project.resolve("domain/src/main/resources/db.xml"), "<x/>");
        write(project.resolve("app/pom.xml"), module("shop-app", """
            <properties><maven.compiler.release>21</maven.compiler.release></properties>
            """, "<dependency><groupId>" + GROUP + "</groupId><artifactId>shop-domain</artifactId><version>"
                + "${project.version}</version></dependency>"
                + "<dependency><groupId>" + GROUP + "</groupId><artifactId>lib</artifactId></dependency>"));
        write(project.resolve("app/src/main/java/demo/App.java"), "package demo; public class App {}");
        return project;
    }

    private static String module(final String artifactId, final String more, final String dependencies) {
        return """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <parent><groupId>%s</groupId><artifactId>shop</artifactId><version>${revision}</version></parent>
              <artifactId>%s</artifactId>
              %s
              <dependencies>%s</dependencies>
            </project>
            """.formatted(GROUP, artifactId, more, dependencies);
    }

    private static String project(final String artifactId, final String version, final String packaging,
            final String more, final String dependencies) {
        return """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <groupId>%s</groupId>
              <artifactId>%s</artifactId>
              <version>%s</version>
              <packaging>%s</packaging>
              %s
              <dependencies>%s</dependencies>
            </project>
            """.formatted(GROUP, artifactId, version, packaging, more, dependencies);
    }

    private static String dependency(final String artifactId, final String version, final String scope) {
        return "<dependency><groupId>" + GROUP + "</groupId><artifactId>" + artifactId + "</artifactId><version>"
            + version + "</version><scope>" + scope + "</scope></dependency>";
    }

    private void artifact(final String artifactId, final String version, final String dependencies)
            throws IOException {
        pom(artifactId, version, "jar", dependencies, "");
        final Path folder = folder(artifactId, version);
        try (OutputStream out = Files.newOutputStream(folder.resolve(artifactId + "-" + version + ".jar"));
                JarOutputStream jar = new JarOutputStream(out, new Manifest())) {
            jar.flush();
        }
    }

    private void pom(final String artifactId, final String version, final String packaging,
            final String dependencies, final String more) throws IOException {
        Files.writeString(folder(artifactId, version).resolve(artifactId + "-" + version + ".pom"),
            project(artifactId, version, packaging, more, dependencies), StandardCharsets.UTF_8);
    }

    private Path folder(final String artifactId, final String version) throws IOException {
        return Files.createDirectories(repository.resolve(GROUP.replace('.', '/')).resolve(artifactId)
            .resolve(version));
    }

    private static void write(final Path file, final String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
