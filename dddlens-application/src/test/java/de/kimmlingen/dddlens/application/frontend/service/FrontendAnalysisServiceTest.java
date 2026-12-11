package de.kimmlingen.dddlens.application.frontend.service;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiDescriptionPort;
import de.kimmlingen.dddlens.application.frontend.port.out.ApiTextPort;
import de.kimmlingen.dddlens.application.frontend.port.out.FrontendSourcePort;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FrontendAnalysisService")
class FrontendAnalysisServiceTest {

    private static final Path BASE = Path.of("workspace").toAbsolutePath();
    private static final ApiCall CALL = new ApiCall("ApiService", "orders", "GET", "api/orders/${id}", null, null,
        new SourceLocation("src/app/api.service.ts", 12), false);

    private final FrontendSourcePort reader = (name, directory, wrappers) -> Optional.of(new FrontendApplication(
        name, "typescript-angular", List.of(), List.of(), List.of(), List.of(), List.of(CALL), List.of()));
    private final ApiDescriptionPort openApi = (name, source, text) -> "openapi".equals(text) ? Optional.of(
        new ApiSpecification(name, source, List.of(new ApiOperation(name, "findOrder", "GET", "/orders/{id}"))))
        : Optional.empty();
    private final ApiTextPort texts = new ApiTextPort() {
        @Override
        public Optional<String> file(final Path file) {
            return file.equals(BASE.resolve("specs/orders.yaml").normalize()) ? Optional.of("openapi")
                : Optional.empty();
        }

        @Override
        public Optional<String> archive(final Path archive) {
            return Optional.empty();
        }

        @Override
        public Optional<String> address(final String address) {
            return Optional.empty();
        }
    };

    @Test
    @DisplayName("reads the frontend and its specifications and matches the calls with the endpoints")
    void shouldReadAndMatch() {
        final FrontendAnalysisService service = new FrontendAnalysisService(List.of(reader), List.of(openApi), texts,
            null);
        final Frontend entry = new Frontend("web", BASE.resolve("web"), List.of(new ApiSource(ApiSource.Kind.FILE,
            "specs/orders.yaml")), List.of(new PrefixMapping("/api", "shop", "")), List.of());

        final AnalysedFrontend analysed = service.analyse(BASE, entry, Map.of("shop", List.of(new ApiEndpoint("shop",
            "GET", "/orders/{id}", "OrderController", "findOrder"))), RepositorySettings.DEFAULT);

        assertThat(analysed.problems()).isEmpty();
        assertThat(analysed.specifications()).containsOnlyKeys("shop");
        assertThat(analysed.match().calls()).singleElement().satisfies(target -> {
            assertThat(target.operation().operationId()).isEqualTo("findOrder");
            assertThat(target.endpoint().adapter()).isEqualTo("OrderController");
        });
    }

    @Test
    @DisplayName("names what it cannot read: a missing description, an artifact without resolution, an unknown project")
    void shouldNameProblems() {
        final FrontendAnalysisService service = new FrontendAnalysisService(List.of(), List.of(openApi), texts,
            null);
        final Frontend entry = new Frontend("web", BASE.resolve("web"), List.of(new ApiSource(ApiSource.Kind.FILE,
            "specs/missing.yaml"), new ApiSource(ApiSource.Kind.ARTIFACT, "org.example:orders-api:1.0")), List.of(),
            List.of());

        final AnalysedFrontend analysed = service.analyse(BASE, entry, Map.of(), RepositorySettings.DEFAULT);

        assertThat(analysed.read()).isFalse();
        assertThat(analysed.problems()).hasSize(3).anySatisfy(problem -> assertThat(problem).contains(
            "specs/missing.yaml")).anySatisfy(problem -> assertThat(problem).contains("org.example:orders-api:1.0"))
            .anySatisfy(problem -> assertThat(problem).startsWith("no reader knows the project"));
    }

    @Test
    @DisplayName("reads the contracts of the applications and stands an unreadable one with a finding")
    void shouldReadContracts() {
        final FrontendAnalysisService service = new FrontendAnalysisService(List.of(), List.of(openApi), texts,
            null);
        final de.kimmlingen.dddlens.domain.workspace.Application shop =
            new de.kimmlingen.dddlens.domain.workspace.Application("shop", "1", List.of(
                de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate.parse("g:shop")), null,
                BASE.resolve("shop/dddlens.yaml"), new de.kimmlingen.dddlens.domain.workspace.OutputLocation(
                    BASE.resolve("shop"), false), null, false, null);
        final de.kimmlingen.dddlens.domain.workspace.Application billing =
            new de.kimmlingen.dddlens.domain.workspace.Application("billing", "1", List.of(
                de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate.parse("g:billing")), null,
                BASE.resolve("billing/dddlens.yaml"), new de.kimmlingen.dddlens.domain.workspace.OutputLocation(
                    BASE.resolve("billing"), false), null, false, null);
        final de.kimmlingen.dddlens.domain.workspace.Workspace workspace =
            new de.kimmlingen.dddlens.domain.workspace.Workspace(BASE.resolve("dddlens-workspace.yaml"),
                List.of(shop, billing), null, null, null, null, null, null, null, List.of(
                    new de.kimmlingen.dddlens.domain.workspace.ApplicationContracts("shop", List.of(
                        new ApiSource(ApiSource.Kind.FILE, "specs/orders.yaml"),
                        new ApiSource(ApiSource.Kind.FILE, "specs/missing.yaml")), null)));

        final Map<String, List<ApiSpecification>> contracts = service.contracts(workspace,
            RepositorySettings.DEFAULT);

        assertThat(contracts).containsOnlyKeys("shop");
        assertThat(contracts.get("shop")).extracting(ApiSpecification::name)
            .containsExactly("orders", "specs/missing.yaml");
        assertThat(contracts.get("shop").get(1).findings()).singleElement()
            .satisfies(finding -> assertThat(finding.message()).contains("specs/missing.yaml", "cannot be read"));
    }
}
