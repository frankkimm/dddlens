package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentQuery;
import de.kimmlingen.dddlens.application.exploration.model.view.DeploymentView;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceIndex;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.model.view.DeploymentSamples;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.output.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Dateien der Kopien der Auslieferungen")
class DeploymentSourceLocatorTest {

    private static final String SHOP = "https://github.com/example/shop.git";

    @TempDir
    private Path copy;

    private final List<String> fetched = new ArrayList<>();

    private boolean available = true;

    private final DeploymentSourcesPort copies = new DeploymentSourcesPort() {
        @Override
        public FetchedState fetch(final String repository, final String ref, final Path checkouts,
                final boolean fetch, final Duration timeout) {
            fetched.add(repository + "@" + ref + (fetch ? " fetch" : " reuse"));
            return available ? new FetchedState(repository, ref, copy, "0123456789abcdef",
                FetchedState.Status.REUSED, null) : FetchedState.missing(repository, ref,
                    FetchedState.Status.FAILED, "no copy");
        }

        @Override
        public List<DefinitionFiles.File> files(final Path directory, final List<String> paths) {
            return List.of();
        }

        @Override
        public Optional<String> read(final Path file) {
            return Optional.empty();
        }
    };

    private final TextFilePort files = new TextFilePort() {
        @Override
        public Optional<String> read(final Path file) {
            try {
                return Files.isRegularFile(file) ? Optional.of(Files.readString(file, StandardCharsets.UTF_8))
                    : Optional.empty();
            } catch (final IOException e) {
                return Optional.empty();
            }
        }

        @Override
        public Optional<Instant> modified(final Path file) {
            return Optional.empty();
        }

        @Override
        public List<Path> files(final Path directory, final String ending) {
            return List.of();
        }

        @Override
        public List<Path> write(final Path directory, final List<Document> documents) {
            return List.of();
        }
    };

    private final WorkspaceSnapshot snapshot = DeploymentSamples.snapshot();

    @BeforeEach
    void writeChart() throws IOException {
        Files.createDirectories(copy.resolve("charts/order/templates"));
        Files.writeString(copy.resolve("charts/order/templates/deployment.yaml"), "kind: Deployment\n");
    }

    @Test
    @DisplayName("liest eine Datei der Kopie ohne zu holen und verlinkt den Git-Host am Commit")
    void shouldReadAFileOfTheCopy() {
        final ViewAssemblyService views = new ViewAssemblyService(files, (project, type) -> Optional.empty(),
            new DeploymentSourceLocator(copies));

        final DeploymentView.SourceFile file = (DeploymentView.SourceFile) views.assemble(snapshot,
            WorkspaceIndex.of(snapshot), new DeploymentQuery.Source(SHOP, "main",
                "charts/order/templates/deployment.yaml"));

        assertThat(file.text()).isEqualTo("kind: Deployment\n");
        assertThat(file.commit()).isEqualTo("0123456789abcdef");
        assertThat(file.web()).isEqualTo("https://github.com/example/shop/blob/0123456789abcdef/"
            + "charts/order/templates/deployment.yaml");
        assertThat(fetched).containsExactly(SHOP + "@main reuse");
    }

    @Test
    @DisplayName("nennt nur Repositories und Stände der Auslieferungen")
    void shouldOnlyOpenNamedRepositories() {
        final DeploymentSourceLocator locator = new DeploymentSourceLocator(copies);

        assertThatThrownBy(() -> locator.locate(snapshot, "https://example.com/other.git", "main", "a.yaml"))
            .isInstanceOfSatisfying(DddlensException.class, e -> assertThat(e.code())
                .isEqualTo(DddlensException.UNKNOWN_REFERENCE));
        assertThatThrownBy(() -> locator.locate(snapshot, SHOP, "develop", "a.yaml"))
            .isInstanceOf(DddlensException.class);
        assertThat(fetched).isEmpty();
    }

    @Test
    @DisplayName("verlässt die Kopie nicht")
    void shouldStayInTheCopy() {
        final DeploymentSourceLocator locator = new DeploymentSourceLocator(copies);

        assertThatThrownBy(() -> locator.locate(snapshot, SHOP, "main", "../secret.txt"))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> locator.locate(snapshot, SHOP, "main", ".git/config"))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> locator.locate(snapshot, SHOP, "main", "."))
            .isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> locator.locate(snapshot, SHOP, "main", " "))
            .isInstanceOf(DddlensException.class);
        assertThat(locator.locate(snapshot, SHOP, "main", "charts\\order\\Chart.yaml").file())
            .isEqualTo(copy.toAbsolutePath().normalize().resolve("charts/order/Chart.yaml"));
    }

    @Test
    @DisplayName("meldet eine fehlende Kopie und eine fehlende Datei")
    void shouldReportMissingCopiesAndFiles() {
        final ViewAssemblyService views = new ViewAssemblyService(files, (project, type) -> Optional.empty(),
            new DeploymentSourceLocator(copies));
        final WorkspaceIndex index = WorkspaceIndex.of(snapshot);

        assertThatThrownBy(() -> views.assemble(snapshot, index, new DeploymentQuery.Source(SHOP, "main",
            "charts/order/values.yaml"))).isInstanceOf(DddlensException.class);
        available = false;
        assertThatThrownBy(() -> views.assemble(snapshot, index, new DeploymentQuery.Source(SHOP, "main",
            "charts/order/templates/deployment.yaml"))).isInstanceOf(DddlensException.class);
        assertThatThrownBy(() -> new ViewAssemblyService(files, (project, type) -> Optional.empty()).assemble(
            snapshot, index, new DeploymentQuery.Source(SHOP, "main", "charts/order/Chart.yaml")))
            .isInstanceOf(DddlensException.class);
    }
}
