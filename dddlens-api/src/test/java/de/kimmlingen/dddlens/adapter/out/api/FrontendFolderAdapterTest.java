package de.kimmlingen.dddlens.adapter.out.api;

import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrontendFolderAdapter")
class FrontendFolderAdapterTest {

    private static final String ANGULAR = """
        { "dependencies": { "@angular/core": "19.0.0" },
          "scripts": { "api": "openapi-typescript ../api/orders.yaml -o src/app/api.ts" } }
        """;

    @TempDir
    private Path root;

    private final FrontendFolderAdapter adapter = new FrontendFolderAdapter(new ApplicationSettingsAdapter());

    @Test
    @DisplayName("finds the folders of frontends, but none in node_modules, nested in a frontend or without Angular")
    void shouldFindFrontendFolders() throws IOException {
        write(root.resolve("backend/src/main/web-app/package.json"), ANGULAR);
        write(root.resolve("backend/src/main/web-app/node_modules/x/package.json"), ANGULAR);
        write(root.resolve("backend/src/main/web-app/projects/lib/package.json"), ANGULAR);
        write(root.resolve("shop-web/package.json"), ANGULAR);
        write(root.resolve("node_modules/y/package.json"), ANGULAR);
        write(root.resolve("tools/package.json"), "{ \"dependencies\": { \"left-pad\": \"1.0.0\" } }");

        assertThat(adapter.frontendFolders(root)).containsExactly(root.resolve("backend/src/main/web-app"),
            root.resolve("shop-web"));
        assertThat(adapter.frontendFolders(root.resolve("missing"))).isEmpty();
    }

    @Test
    @DisplayName("reads the framework, the scripts and the proxy configuration named in angular.json")
    void shouldReadAFrontend() throws IOException {
        write(root.resolve("package.json"), ANGULAR);
        write(root.resolve("angular.json"), """
            { "projects": { "web": { "architect": { "serve": { "options": { "proxyConfig": "proxy.json" } } } } } }
            """);
        write(root.resolve("proxy.json"), """
            { "/api/orders": { "target": "http://localhost:8081", "pathRewrite": { "^/api/orders": "" } } }
            """);

        assertThat(adapter.frontend(root)).hasValueSatisfying(folder -> {
            assertThat(folder.framework()).isEqualTo("angular");
            assertThat(folder.scripts()).containsKey("api");
            assertThat(folder.proxy()).singleElement().satisfies(entry -> {
                assertThat(entry.context()).isEqualTo("/api/orders");
                assertThat(entry.target()).isEqualTo("http://localhost:8081");
                assertThat(entry.rewrite()).isEmpty();
            });
        });
    }

    @Test
    @DisplayName("reads proxy.conf.json without angular.json and finds no frontend without package.json or Angular")
    void shouldReadTheDefaultProxyConfiguration() throws IOException {
        write(root.resolve("web/package.json"), ANGULAR);
        write(root.resolve("web/proxy.conf.json"), """
            { "/api": { "target": "http://localhost:8080" } }
            """);
        write(root.resolve("plain/package.json"), "{ \"devDependencies\": { \"typescript\": \"5.0.0\" } }");
        write(root.resolve("broken/package.json"), "{ not json");

        assertThat(adapter.frontend(root.resolve("web"))).hasValueSatisfying(folder -> assertThat(folder.proxy())
            .singleElement().satisfies(entry -> {
                assertThat(entry.context()).isEqualTo("/api");
                assertThat(entry.rewrite()).isNull();
            }));
        assertThat(adapter.frontend(root.resolve("plain"))).isEmpty();
        assertThat(adapter.frontend(root.resolve("broken"))).isEmpty();
        assertThat(adapter.frontend(root.resolve("missing"))).isEmpty();
    }

    @Test
    @DisplayName("takes the HTTP port of the development profile from the properties first")
    void shouldReadTheDevelopmentPortFromProperties() throws IOException {
        write(root.resolve("app/src/main/resources/application.properties"), """
            quarkus.http.port=8080
            %dev.quarkus.http.port=8081
            """);

        assertThat(adapter.httpPort(root)).hasValue(8081);
    }

    @Test
    @DisplayName("reads the HTTP port from YAML and prefers the configuration of the development profile")
    void shouldReadThePortFromYaml() throws IOException {
        write(root.resolve("app/src/main/resources/application.yaml"), """
            server:
              port: 8090
            """);
        write(root.resolve("app/src/main/resources/application-dev.yml"), """
            quarkus:
              http:
                port: "9090"
              name: [ a, b ]
            """);

        assertThat(adapter.httpPort(root)).hasValue(9090);
    }

    @Test
    @DisplayName("finds no HTTP port outside src/main/resources, in target, without a valid value or without a folder")
    void shouldFindNoPort() throws IOException {
        write(root.resolve("app/application.properties"), "quarkus.http.port=8081\n");
        write(root.resolve("app/target/src/main/resources/application.properties"), "quarkus.http.port=8082\n");
        write(root.resolve("app/src/main/resources/application.properties"), "quarkus.http.port=${PORT}\n");
        write(root.resolve("app/src/main/resources/application.yml"), "{ broken: [");

        assertThat(adapter.httpPort(root)).isEmpty();
        assertThat(adapter.httpPort(root.resolve("missing"))).isEmpty();
    }

    private static void write(final Path file, final String text) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }
}
