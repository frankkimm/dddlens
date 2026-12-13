package de.kimmlingen.dddlens.application.deployment;

import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentDiscoveryService;
import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class DeploymentDiscoveryServiceTest {

    private static final String SHOP = "https://git.example.com/shop.git";
    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    @TempDir
    private Path dir;

    private final DeploymentSourcesPort sources = new DeploymentSourcesPort() {
        @Override
        public FetchedState fetch(final String repository, final String ref, final Path checkouts,
                final boolean fetch, final Duration timeout) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<DefinitionFiles.File> files(final Path directory, final List<String> paths) {
            return directory.endsWith("order") ? List.of(new DefinitionFiles.File("helm/order/Chart.yaml",
                "name: order\n")) : List.of(new DefinitionFiles.File("apps/shop.yaml",
                    "kind: ApplicationSet\n"));
        }

        @Override
        public Optional<String> read(final Path file) {
            return Optional.empty();
        }
    };

    /** Reads every file with a kind of definition as a definition, as an extension for deliveries would. */
    private final DeploymentAnalysisPort analysis = new DeploymentAnalysisPort() {
        @Override
        public boolean available() {
            return true;
        }

        @Override
        public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
            return files.files().stream().filter(file -> file.text().startsWith("kind: ApplicationSet"))
                .map(file -> new DeliveryDefinition("shop", DeliveryDefinition.Kind.AGGREGATE, null, null, null,
                    null, new DeliveryDefinition.Origin(files.repository(), files.ref(), file.path(), 1), null))
                .toList();
        }

        @Override
        public RenderResult render(final ChartRequest request) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<String, ResourceIcon> icons() {
            return Map.of();
        }
    };

    private Application application(final String name, final ProjectSource project) {
        return new Application(name, "1.0", List.of(ArtifactCoordinate.parse("g:" + name)), null,
            dir.resolve(name + ".yaml"), new OutputLocation(dir.resolve("out/" + name), false), null, false, null,
            null, project);
    }

    @Test
    @DisplayName("proposes one source per local project and fetched repository, none for a workspace with deliveries")
    void shouldProposeSourcesOfTheProjects() throws IOException {
        Files.createDirectories(dir.resolve("order"));
        final RepositorySource shop = new RepositorySource(SHOP, COMMIT, null, false);
        final Workspace workspace = new Workspace(dir.resolve("docs/dddlens-workspace.yaml"), List.of(
            application("order", new ProjectSource(dir.resolve("order"), null, null, SourceSelection.AUTO)),
            application("shop", new ProjectSource(null, shop, null, SourceSelection.AUTO)),
            application("missing", new ProjectSource(dir.resolve("missing"), null, null, SourceSelection.AUTO))));
        Files.createDirectories(workspace.checkouts().resolve(shop.checkoutPath()));
        final DeploymentDiscoveryService service = new DeploymentDiscoveryService(sources, analysis);

        final List<DeploymentSettings.Source> proposed = service.propose(workspace);

        assertThat(proposed).extracting(DeploymentSettings.Source::repository, DeploymentSettings.Source::ref)
            .containsExactly(tuple("../order", "HEAD"),
                tuple(SHOP, COMMIT));
        assertThat(proposed.getFirst().charts()).extracting(DeploymentSettings.ChartSetting::path)
            .containsExactly("helm/order");
        assertThat(proposed.get(1).paths()).containsExactly("apps");
        assertThat(service.propose(workspace.withDeployment(new DeploymentSettings(List.of(proposed.getFirst()),
            null, null, null, null, null, null)))).isEmpty();
    }

    @Test
    @DisplayName("without an extension for deliveries proposes only the charts")
    void shouldProposeOnlyChartsWithoutExtension() throws IOException {
        Files.createDirectories(dir.resolve("order"));
        Files.createDirectories(dir.resolve("shop"));
        final DeploymentAnalysisPort none = new DeploymentAnalysisPort() {
            @Override
            public boolean available() {
                return false;
            }

            @Override
            public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
                throw new UnsupportedOperationException();
            }

            @Override
            public RenderResult render(final ChartRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Map<String, ResourceIcon> icons() {
                return Map.of();
            }
        };
        final DeploymentDiscoveryService service = new DeploymentDiscoveryService(sources, none);

        assertThat(service.propose("../order", "HEAD", dir.resolve("order"))).isPresent();
        assertThat(service.propose("../shop", "HEAD", dir.resolve("shop"))).isEmpty();
    }
}
