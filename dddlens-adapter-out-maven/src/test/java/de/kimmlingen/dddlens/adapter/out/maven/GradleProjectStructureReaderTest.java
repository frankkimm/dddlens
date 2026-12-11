package de.kimmlingen.dddlens.adapter.out.maven;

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

/**
 * Reads Gradle builds through the project structure adapter against a local repository built in the test, offline,
 * with a settings file of its own; Gradle never runs.
 */
@DisplayName("GradleProjectStructureReader")
class GradleProjectStructureReaderTest {

    private static final String GROUP = "com.example.test";
    private static final String BOOT = "org.springframework.boot";

    private final MavenProjectStructureAdapter adapter = new MavenProjectStructureAdapter();

    @TempDir
    private Path dir;

    private Path repository;

    private RepositorySettings settings;

    @BeforeEach
    void createRepository() throws IOException {
        repository = dir.resolve("repo");
        artifact(GROUP, "lib", "1.0", dependency(GROUP, "util", "1.0", "runtime"));
        artifact(GROUP, "lib", "2.0", "");
        artifact(GROUP, "util", "1.0", "");
        artifact(GROUP, "extra", "3.0", "");
        artifact(GROUP, "testlib", "1.0", "");
        pom(GROUP, "lib-bom", "1", "pom", "", """
            <dependencyManagement><dependencies>
              <dependency><groupId>%s</groupId><artifactId>lib</artifactId><version>2.0</version></dependency>
            </dependencies></dependencyManagement>
            """.formatted(GROUP));
        pom(BOOT, "spring-boot-dependencies", "9.9.0", "pom", "", """
            <properties><boot.version>9.9.0</boot.version></properties>
            <dependencyManagement><dependencies>
              <dependency><groupId>%s</groupId><artifactId>spring-boot</artifactId><version>${boot.version}</version>
              </dependency>
            </dependencies></dependencyManagement>
            """.formatted(BOOT));
        artifact(BOOT, "spring-boot", "9.9.0", "");
        final Path settingsFile = Files.writeString(dir.resolve("settings.xml"), """
            <settings>
              <offline>true</offline>
            </settings>
            """, StandardCharsets.UTF_8);
        settings = new RepositorySettings(repository, settingsFile);
    }

    @Test
    @DisplayName("reads projects, renamed projects, folders, group, version and level of a Groovy build")
    void shouldReadGroovyMultiProjectBuild() throws IOException {
        final Path build = shop();

        final ProjectStructure structure = adapter.read(build, settings);

        assertThat(structure.root()).isEqualTo(build.toAbsolutePath().normalize());
        assertThat(structure.modules()).extracting(module -> module.coordinate().toString())
            .containsExactly("com.example.shop:shop:2.0", "com.example.shop:shop-domain:2.0",
                "com.example.shop:apps:2.0", "com.example.shop:shop-app:2.0");
        final ProjectModule domain = structure.modules().get(1);
        assertThat(domain.directory()).isEqualTo(build.resolve("core/domain"));
        assertThat(domain.sourceRoots()).containsExactly(build.resolve("core/domain/src/main/java"));
        assertThat(domain.resourceRoots()).containsExactly(build.resolve("core/domain/src/main/resources"));
        assertThat(domain.outputDirectory()).isEqualTo(build.resolve("core/domain/build/classes/java/main"));
        assertThat(domain.release()).isEqualTo("21");
        assertThat(domain.encoding()).isEqualTo("ISO-8859-1");
        final ProjectModule app = structure.modules().get(3);
        assertThat(app.directory()).isEqualTo(build.resolve("apps/shop-app"));
        assertThat(app.release()).isEqualTo("17");
        assertThat(structure.analysableModules()).extracting(module -> module.coordinate().artifactId())
            .containsExactly("shop-domain", "shop-app");
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactlyInAnyOrder("lib-1.0.jar", "util-1.0.jar", "extra-3.0.jar");
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("reads a project inside a build with the settings, properties and catalog of the build")
    void shouldReadProjectInsideBuild() throws IOException {
        final Path build = shop();

        final ProjectStructure structure = adapter.read(build.resolve("apps/shop-app"), settings);

        assertThat(structure.modules()).extracting(module -> module.coordinate().toString())
            .containsExactly("com.example.shop:shop-app:2.0");
        assertThat(structure.modules().getFirst().release()).isEqualTo("17");
        // the project outside the folder comes from the repository, where it is missing; what it brings is there
        assertThat(structure.unresolved()).anySatisfy(entry -> assertThat(entry).contains("shop-domain"));
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .contains("lib-1.0.jar", "extra-3.0.jar");
    }

    @Test
    @DisplayName("names a project outside the folder without a known version as not resolved")
    void shouldNameOutsideProjectWithoutVersion() throws IOException {
        final Path build = dir.resolve("noversion");
        write(build.resolve("settings.gradle"), "include 'core', 'app'");
        write(build.resolve("build.gradle"), "subprojects { group = 'com.example.nv' }");
        write(build.resolve("core/build.gradle"), "dependencies { api 'com.example.test:extra:3.0' }");
        write(build.resolve("app/build.gradle"), "dependencies { implementation project(':core') }");
        write(build.resolve("app/src/main/java/demo/App.java"), "package demo; class App {}");

        final ProjectStructure structure = adapter.read(build.resolve("app"), settings);

        // the entry lands in reports that are checked in, so it names no local path
        assertThat(structure.unresolved()).anySatisfy(entry -> assertThat(entry)
            .contains("com.example.nv:core").contains("without a known version")
            .doesNotContain(build.toString()));
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactly("extra-3.0.jar");
    }

    @Test
    @DisplayName("reads a Kotlin build with version catalog, bundle and platform")
    void shouldReadKotlinBuildWithCatalogAndPlatform() throws IOException {
        final Path build = dir.resolve("kotlin");
        write(build.resolve("settings.gradle.kts"), """
            rootProject.name = "kt"
            include(":app")
            """);
        write(build.resolve("gradle/libs.versions.toml"), """
            [versions]
            util = "1.0"   # used by a bundle
            extra = { strictly = "3.0" }

            [libraries]
            lib = { module = "com.example.test:lib" }
            lib-bom = "com.example.test:lib-bom:1"
            util = { group = "com.example.test", name = "util", version.ref = "util" }
            extra = { module = "com.example.test:extra", version.ref = "extra" }

            [bundles]
            base = [
              "util",
              "extra",
            ]
            """);
        write(build.resolve("app/build.gradle.kts"), """
            plugins {
                `java-library`
            }
            group = "com.example.kt"
            version = "0.1"
            java {
                toolchain {
                    languageVersion.set(JavaLanguageVersion.of(25))
                }
            }
            dependencies {
                implementation(platform(libs.lib.bom))
                implementation(libs.lib) {
                    exclude(group = "com.example.test", module = "util")
                }
                api(libs.bundles.base)
                testImplementation("com.example.test:testlib:1.0")
            }
            """);
        write(build.resolve("app/src/main/java/demo/App.java"), "package demo; class App {}");

        final ProjectStructure structure = adapter.read(build, settings);

        assertThat(structure.modules()).extracting(module -> module.coordinate().toString())
            .containsExactly("kt:kt:unspecified", "com.example.kt:app:0.1");
        assertThat(structure.modules().get(1).release()).isEqualTo("25");
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactlyInAnyOrder("lib-2.0.jar", "util-1.0.jar", "extra-3.0.jar");
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("takes versions from the BOM of the Spring Boot plugin with the dependency management plugin")
    void shouldTakeVersionsFromBootPluginBom() throws IOException {
        final Path build = dir.resolve("boot");
        write(build.resolve("build.gradle"), """
            plugins {
                id 'java'
                id 'org.springframework.boot' version '9.9.0'
                id 'io.spring.dependency-management' version '1.1.7'
            }
            group = 'com.example.boot'
            version = '1.0'
            java { sourceCompatibility = JavaVersion.VERSION_1_8 }
            dependencies {
                implementation 'org.springframework.boot:spring-boot'
            }
            """);
        write(build.resolve("src/main/java/demo/App.java"), "package demo; class App {}");

        final ProjectStructure structure = adapter.read(build, settings);

        assertThat(structure.modules()).singleElement().satisfies(module -> {
            assertThat(module.coordinate().toString()).isEqualTo("com.example.boot:boot:1.0");
            assertThat(module.release()).isEqualTo("8");
        });
        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactly("spring-boot-9.9.0.jar");
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("takes the version of the Boot BOM from the plugin in the catalog and the root script")
    void shouldTakeBootBomCoordinatesFromCatalogPlugin() throws IOException {
        final Path build = dir.resolve("bootcatalog");
        write(build.resolve("settings.gradle"), "include 'app'");
        write(build.resolve("gradle/libs.versions.toml"), """
            [versions]
            boot = "9.9.0"
            [libraries]
            spring-boot = { module = "org.springframework.boot:spring-boot" }
            [plugins]
            spring-boot = { id = "org.springframework.boot", version.ref = "boot" }
            """);
        write(build.resolve("build.gradle"), "plugins { alias libs.plugins.spring.boot apply false }");
        write(build.resolve("app/build.gradle"), """
            import org.springframework.boot.gradle.plugin.SpringBootPlugin
            plugins { alias libs.plugins.spring.boot }
            dependencies {
                implementation platform(SpringBootPlugin.BOM_COORDINATES)
                implementation libs.spring.boot
            }
            """);
        write(build.resolve("app/src/main/java/demo/App.java"), "package demo; class App {}");

        final ProjectStructure structure = adapter.read(build.resolve("app"), settings);

        assertThat(structure.classpath()).extracting(path -> path.getFileName().toString())
            .containsExactly("spring-boot-9.9.0.jar");
        assertThat(structure.unresolved()).isEmpty();
    }

    @Test
    @DisplayName("names what cannot be read from the scripts instead of failing")
    void shouldNameUnreadableDependencies() throws IOException {
        final Path build = dir.resolve("unreadable");
        write(build.resolve("build.gradle"), """
            dependencies {
                implementation libs.unknown
                implementation 'com.example.test:util'
                implementation 'com.example.test:missing:9.9'
                implementation "com.example.test:lib:${libVersion}"
            }
            """);
        write(build.resolve("gradle.properties"), "libVersion=1.0");

        final ProjectStructure structure = adapter.read(build, settings);

        assertThat(structure.unresolved()).anySatisfy(entry -> assertThat(entry).contains("libs.unknown"))
            .anySatisfy(entry -> assertThat(entry).contains("com.example.test:util").contains("no version"))
            .anySatisfy(entry -> assertThat(entry).contains("missing"));
        assertThat(structure.modules()).singleElement()
            .satisfies(module -> assertThat(module.analysable()).isFalse());
    }

    /** A Groovy build with a renamed project in another folder, a nested project and shared settings. */
    private Path shop() throws IOException {
        final Path build = dir.resolve("shop");
        write(build.resolve("settings.gradle"), """
            rootProject.name = 'shop'
            include(
                'domain',     // the core
                'apps:shop-app',
            )
            project(':domain').name = 'shop-domain'
            project(':domain').projectDir = file('core/domain')
            /* includeBuild 'other' */
            """);
        write(build.resolve("gradle.properties"), "version=2.0\nextraVersion=3.0\n");
        write(build.resolve("build.gradle"), """
            buildscript { dependencies { classpath 'com.example.test:testlib:1.0' } }
            allprojects {
                group = "com.example.shop"
            }
            subprojects {
                apply plugin: 'java'
                java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
                tasks.withType(JavaCompile).configureEach { options.encoding = 'ISO-8859-1' }
            }
            """);
        write(build.resolve("core/domain/build.gradle"), """
            ext {
                libVersion = '1.0'
            }
            dependencies {
                api "com.example.test:lib:$libVersion"
                testImplementation 'com.example.test:testlib:1.0'
            }
            """);
        write(build.resolve("core/domain/src/main/java/demo/Order.java"), "package demo; class Order {}");
        write(build.resolve("core/domain/src/main/resources/db.xml"), "<x/>");
        write(build.resolve("apps/shop-app/build.gradle"), """
            sourceCompatibility = '17'
            dependencies {
                implementation project(':shop-domain')
                compileOnly group: 'com.example.test', name: 'extra', version: extraVersion
            }
            """);
        write(build.resolve("apps/shop-app/src/main/java/demo/App.java"), "package demo; class App {}");
        return build;
    }

    private static String dependency(final String group, final String artifactId, final String version,
            final String scope) {
        return "<dependency><groupId>" + group + "</groupId><artifactId>" + artifactId + "</artifactId><version>"
            + version + "</version><scope>" + scope + "</scope></dependency>";
    }

    private void artifact(final String group, final String artifactId, final String version,
            final String dependencies) throws IOException {
        pom(group, artifactId, version, "jar", dependencies, "");
        try (OutputStream out = Files.newOutputStream(folder(group, artifactId, version)
            .resolve(artifactId + "-" + version + ".jar")); JarOutputStream jar = new JarOutputStream(out,
                new Manifest())) {
            jar.flush();
        }
    }

    private void pom(final String group, final String artifactId, final String version, final String packaging,
            final String dependencies, final String more) throws IOException {
        Files.writeString(folder(group, artifactId, version).resolve(artifactId + "-" + version + ".pom"), """
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <groupId>%s</groupId>
              <artifactId>%s</artifactId>
              <version>%s</version>
              <packaging>%s</packaging>
              %s
              <dependencies>%s</dependencies>
            </project>
            """.formatted(group, artifactId, version, packaging, more, dependencies), StandardCharsets.UTF_8);
    }

    private Path folder(final String group, final String artifactId, final String version) throws IOException {
        return Files.createDirectories(repository.resolve(group.replace('.', '/')).resolve(artifactId)
            .resolve(version));
    }

    private static void write(final Path file, final String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
