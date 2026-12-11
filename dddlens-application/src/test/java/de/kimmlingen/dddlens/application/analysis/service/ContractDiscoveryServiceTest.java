package de.kimmlingen.dddlens.application.analysis.service;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiTextPort;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationContracts;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ContractDiscoveryService")
class ContractDiscoveryServiceTest {

    private static final Path ROOT = Path.of("/work").toAbsolutePath();
    private static final Path DOCS = ROOT.resolve("docs");
    private static final Path PROJECT = ROOT.resolve("shop");
    private static final Path REPOSITORY = ROOT.resolve(".m2/repository");
    private static final Path EVENTS_JAR = REPOSITORY.resolve("com/example/events/shop-events/1.2.0/shop-events-1.2.0.jar");
    private static final Path OTHER_JAR = REPOSITORY.resolve("com/example/rest/shop-rest/1.0.0/shop-rest-1.0.0.jar");
    private static final Path GRADLE_JAR = ROOT.resolve(
        ".gradle/caches/modules-2/files-2.1/com.example.billing/billing-events/2.0.0/abc123/billing-events-2.0.0.jar");

    private final ApiTextPort texts = new ApiTextPort() {

        @Override
        public Optional<String> file(final Path file) {
            return Optional.empty();
        }

        @Override
        public Optional<String> archive(final Path archive) {
            return Optional.empty();
        }

        @Override
        public Optional<String> address(final String address) {
            return Optional.empty();
        }

        @Override
        public List<String> descriptions(final Path archive) {
            if (archive.equals(OTHER_JAR)) {
                return List.of("jar:" + archive.toUri() + "!/META-INF/openapi.yaml");
            }
            return List.of("jar:" + archive.toUri() + "!/META-INF/asyncapi.yaml");
        }

        @Override
        public List<Path> asyncApiFiles(final Path directory) {
            return directory.equals(PROJECT) ? List.of(PROJECT.resolve("src/main/asyncapi/events.yaml"),
                PROJECT.resolve("contracts/listed.yaml")) : List.of();
        }
    };

    private final ContractDiscoveryService service = new ContractDiscoveryService(texts);

    @Test
    @DisplayName("Schlägt AsyncAPI-Dateien des Projekts und Jars der Abhängigkeiten vor, die der Workspace noch nicht nennt")
    void shouldProposeWhatTheWorkspaceDoesNotList() {
        final Workspace workspace = workspace(List.of(new ApiSource(ApiSource.Kind.FILE, "../shop/contracts/listed.yaml"),
            new ApiSource(ApiSource.Kind.ARTIFACT, "com.example.billing:billing-events:1.0.0")));

        final List<ApiSource> proposed = service.propose(workspace, "shop", PROJECT, List.of(PROJECT.resolve(
            "target/classes"), EVENTS_JAR, OTHER_JAR, GRADLE_JAR, EVENTS_JAR));

        assertThat(proposed).containsExactly(new ApiSource(ApiSource.Kind.FILE, "../shop/src/main/asyncapi/events.yaml"),
            new ApiSource(ApiSource.Kind.ARTIFACT, "com.example.events:shop-events:1.2.0"));
    }

    @Test
    @DisplayName("Schlägt nichts vor, wenn der Workspace alles nennt oder nichts gefunden wird")
    void shouldProposeNothingWhenAllIsListed() {
        final Workspace workspace = workspace(List.of(new ApiSource(ApiSource.Kind.FILE,
            "../shop/src/main/asyncapi/events.yaml"), new ApiSource(ApiSource.Kind.FILE,
                "../shop/contracts/listed.yaml"), new ApiSource(ApiSource.Kind.ARTIFACT,
                    "com.example.events:shop-events:1.0.0")));

        assertThat(service.propose(workspace, "shop", PROJECT, List.of(EVENTS_JAR))).isEmpty();
        assertThat(service.propose(workspace(List.of()), "shop", null, null)).isEmpty();
    }

    @Test
    @DisplayName("Liest die Koordinate eines Jars aus dem Maven-Repository und dem Gradle-Cache")
    void shouldTellTheCoordinateOfAJar() {
        assertThat(ContractDiscoveryService.coordinate(EVENTS_JAR)).contains("com.example.events:shop-events:1.2.0");
        assertThat(ContractDiscoveryService.coordinate(GRADLE_JAR)).contains("com.example.billing:billing-events:2.0.0");
        assertThat(ContractDiscoveryService.coordinate(ROOT.resolve("libs/a/b/c/events.jar"))).isEmpty();
        assertThat(ContractDiscoveryService.coordinate(ROOT.resolve("repository/x/1.0/x-1.0.jar"))).isEmpty();
    }

    private static Workspace workspace(final List<ApiSource> apis) {
        final Application shop = new Application("shop", "1.0", List.of(ArtifactCoordinate.parse("g:shop")), null,
            PROJECT.resolve("dddlens.yaml"), new OutputLocation(ROOT.resolve("out/shop"), false), null, false);
        return new Workspace(DOCS.resolve("dddlens-workspace.yaml"), List.of(shop), null, null, null, null, null, null,
            null, List.of(new ApplicationContracts("shop", apis, List.of())));
    }
}
