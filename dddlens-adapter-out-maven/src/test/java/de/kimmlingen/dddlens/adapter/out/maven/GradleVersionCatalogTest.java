package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.adapter.out.maven.GradleVersionCatalog.Library;
import de.kimmlingen.dddlens.adapter.out.maven.GradleVersionCatalog.Plugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reads version catalogs from text.
 */
@DisplayName("GradleVersionCatalog")
class GradleVersionCatalogTest {

    private static final GradleVersionCatalog CATALOG = GradleVersionCatalog.parse("""
        # versions of the build
        [versions]
        boot = "3.4.0"
        "quoted-key" = '1.2'
        rich = { strictly = "[2.0, 3.0[", prefer = "2.5" }

        [libraries]
        boot-starter = { module = "org.springframework.boot:spring-boot-starter", version.ref = "boot" }
        plain = "com.example:plain:1.0" # trailing comment
        split = { group = "com.example", name = "split", version = { require = "4.0" } }
        managed = { module = "com.example:managed" }
        quoted = { module = "com.example:quoted", version.ref = "quoted-key" }

        [bundles]
        all = ["plain", "split"]

        [plugins]
        boot = { id = "org.springframework.boot", version.ref = "boot" }
        short = "com.example.plugin:0.9"
        """);

    @Test
    @DisplayName("finds libraries by their accessor with plain, referenced, rich and missing versions")
    void shouldFindLibraries() {
        assertThat(CATALOG.library("boot.starter")).contains(
            new Library("org.springframework.boot", "spring-boot-starter", "3.4.0"));
        assertThat(CATALOG.library("plain")).contains(new Library("com.example", "plain", "1.0"));
        assertThat(CATALOG.library("split")).contains(new Library("com.example", "split", "4.0"));
        assertThat(CATALOG.library("managed")).contains(new Library("com.example", "managed", null));
        assertThat(CATALOG.library("quoted")).contains(new Library("com.example", "quoted", "1.2"));
        assertThat(CATALOG.library("unknown")).isEmpty();
    }

    @Test
    @DisplayName("finds versions, bundles and plugins")
    void shouldFindVersionsBundlesAndPlugins() {
        assertThat(CATALOG.version("rich")).contains("[2.0, 3.0[");
        assertThat(CATALOG.bundle("all")).extracting(Library::name).containsExactly("plain", "split");
        assertThat(CATALOG.plugin("boot")).contains(new Plugin("org.springframework.boot", "3.4.0"));
        assertThat(CATALOG.plugins()).contains(new Plugin("com.example.plugin", "0.9"));
    }
}
