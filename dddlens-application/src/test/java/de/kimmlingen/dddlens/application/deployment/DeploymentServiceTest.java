package de.kimmlingen.dddlens.application.deployment;

import de.kimmlingen.dddlens.application.deployment.model.DeploymentOutcome;
import de.kimmlingen.dddlens.application.deployment.model.FetchedState;
import de.kimmlingen.dddlens.application.deployment.port.out.CatalogPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentAnalysisPort;
import de.kimmlingen.dddlens.application.deployment.port.out.DeploymentSourcesPort;
import de.kimmlingen.dddlens.application.deployment.service.DeploymentService;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.ChartRequest;
import de.kimmlingen.dddlens.domain.deployment.DefinitionFiles;
import de.kimmlingen.dddlens.domain.deployment.Delivery;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.DependencyBuild;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.RenderResult;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Runs the gathering of deliveries against stand-ins of the extensions and a folder as the fetched copy.
 */
@DisplayName("DeploymentService")
class DeploymentServiceTest {

    private static final String REPO = "https://git.example.com/shop-deploy.git";

    @TempDir
    private Path dir;

    private final List<String> fetched = new ArrayList<>();
    private final List<ChartRequest> rendered = new ArrayList<>();

    private Path copy() throws IOException {
        final Path copy = dir.resolve("copy");
        Files.createDirectories(copy.resolve("charts/order"));
        Files.writeString(copy.resolve("charts/order/Chart.yaml"), "name: order\nversion: 1.2.0\nappVersion: \"1.4\"\n",
            StandardCharsets.UTF_8);
        Files.createDirectories(copy.resolve("env"));
        Files.writeString(copy.resolve("env/values-test.yaml"), "replicas: 1\n", StandardCharsets.UTF_8);
        Files.writeString(copy.resolve("env/values-prod.yaml"), "replicas: 3\n", StandardCharsets.UTF_8);
        return copy;
    }

    private DeploymentSourcesPort sources(final Path copy) {
        return new DeploymentSourcesPort() {
            @Override
            public FetchedState fetch(final String repository, final String ref, final Path checkouts,
                    final boolean fetch, final Duration timeout) {
                fetched.add(repository + "@" + ref);
                return "missing".equals(ref) ? FetchedState.missing(repository, ref,
                    FetchedState.Status.UNKNOWN_REF, "no such branch")
                    : new FetchedState(repository, ref, copy, "abc123", FetchedState.Status.FETCHED, null);
            }

            @Override
            public List<DefinitionFiles.File> files(final Path directory, final List<String> paths) {
                final List<DefinitionFiles.File> files = new ArrayList<>();
                try (var walk = Files.walk(directory)) {
                    walk.filter(Files::isRegularFile).forEach(file -> files.add(new DefinitionFiles.File(
                        directory.relativize(file).toString().replace('\\', '/'), "")));
                } catch (final IOException e) {
                    throw new IllegalStateException(e);
                }
                return files;
            }

            @Override
            public Optional<String> read(final Path file) {
                try {
                    return Files.isRegularFile(file) ? Optional.of(Files.readString(file)) : Optional.empty();
                } catch (final IOException e) {
                    return Optional.empty();
                }
            }
        };
    }

    private DeploymentAnalysisPort analysis(final List<DeliveryDefinition> definitions) {
        return new DeploymentAnalysisPort() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
                return definitions;
            }

            @Override
            public RenderResult render(final ChartRequest request) {
                rendered.add(request);
                return RenderResult.rendered(List.of(new Resource("Deployment", "apps", "order", null, null, null,
                    "templates/deployment.yaml", new ResourceConcept.Workload(ImageRef.parse("example/order:1.4"),
                        1, Map.of("memory", "256Mi"), null, List.of(new ResourceConcept.Probe("liveness", "/q/health",
                            "8080")), null, null, Map.of("app", "order"), false), null)));
            }

            @Override
            public Map<String, ResourceIcon> icons() {
                return Map.of("Deployment", new ResourceIcon("Deployment", ResourceIcon.Origin.OFFICIAL, "<svg/>",
                    null, null), "Ingress", new ResourceIcon("Ingress", ResourceIcon.Origin.OFFICIAL, "<svg/>", null,
                        null));
            }
        };
    }

    private static final CatalogPort NO_CATALOG = (file, text) -> List.of();

    private static DeliveryDefinition definition(final String name, final String ref, final String namespace) {
        return definition(name, ref, namespace, "charts/order");
    }

    private static DeliveryDefinition definition(final String name, final String ref, final String namespace,
            final String chart) {
        return new DeliveryDefinition(name, DeliveryDefinition.Kind.GENERATED, List.of(new DeliveryDefinition.Source(
            REPO, ref, chart, List.of(new DeliveryDefinition.ValuesReference(REPO, "main",
                "env/values-test.yaml")), false, null)), namespace, null, null,
            new DeliveryDefinition.Origin(REPO, "main", "apps/shop.yaml", 3), null);
    }

    private Workspace workspace(final DeploymentSettings settings) {
        final Application order = new Application("order", "1.0", List.of(ArtifactCoordinate.parse("g:order")),
            null, dir.resolve("order/dddlens.yaml"), new OutputLocation(dir.resolve("out/order"), false), null,
            false);
        return new Workspace(dir.resolve("dddlens-workspace.yaml"), List.of(order)).withDeployment(settings);
    }

    @Test
    @DisplayName("reads, renders and assigns the deliveries of the workspace and keeps them for the run")
    void shouldGatherDeliveries() throws IOException {
        final Path copy = copy();
        final DeploymentService service = new DeploymentService(sources(copy), analysis(List.of(
            definition("order-test", "main", "shop-test"), definition("foreign-app", "main", "other",
                "charts/stock"))), NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, List.of("apps"), null)), null, null, null, null, null, null));

        final SystemModel system = service.apply(workspace, new SystemModel(null, null, null, null, null, null, null,
            null));
        service.apply(workspace, new SystemModel(null, null, null, null, null, null, null, null));

        assertThat(rendered).hasSize(1);
        assertThat(rendered.getFirst().values()).containsExactly(copy.resolve("env/values-test.yaml"));
        assertThat(rendered.getFirst().namespace()).isEqualTo("shop-test");
        final Delivery delivery = system.deployment().deliveries().getFirst();
        assertThat(delivery.applications()).containsExactly("order");
        assertThat(delivery.chart().version()).isEqualTo("1.2.0");
        assertThat(delivery.chart().appVersion()).isEqualTo("1.4");
        assertThat(delivery.chart().commit()).isEqualTo("abc123");
        assertThat(delivery.resources().getFirst().namespace()).isEqualTo("shop-test");
        assertThat(system.deployment().definitions()).extracting(DeliveryDefinition::name)
            .containsExactly("order-test", "foreign-app");
        assertThat(system.deployment().environments()).extracting(environment -> environment.id())
            .containsExactly("shop-test");
        assertThat(system.deployment().icons()).containsOnlyKeys("Deployment");
        assertThat(system.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.VALUES_NOT_DELIVERED);
        assertThat(fetched).containsOnlyOnce(REPO + "@main");
    }

    @ParameterizedTest
    @CsvSource({"BUILT, true", "UNREACHABLE, true", "BUILT, false"})
    @DisplayName("lädt fehlende Unter-Charts einmal je Chart nach und rendert dann neu, oder nennt den Grund")
    void shouldFetchMissingDependencies(final DependencyBuild.Outcome outcome, final boolean build)
            throws IOException {
        final DeploymentAnalysisPort plain = analysis(List.of(definition("order-test", "main", "shop-test"),
            definition("order-prod", "main", "shop-prod")));
        final List<RenderResult.Dependency> omitted = List.of(new RenderResult.Dependency("postgresql", "12.1.0",
            "https://charts.example.com"));
        final List<Path> fetched = new ArrayList<>();
        final DeploymentService service = new DeploymentService(sources(copy()), new DeploymentAnalysisPort() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
                return plain.definitions(files);
            }

            @Override
            public RenderResult render(final ChartRequest request) {
                final RenderResult result = plain.render(request);
                return fetched.isEmpty() || outcome != DependencyBuild.Outcome.BUILT ? result.withOmitted(omitted)
                    : result;
            }

            @Override
            public DependencyBuild buildDependencies(final Path chart, final Duration timeout) {
                fetched.add(chart);
                return outcome == DependencyBuild.Outcome.BUILT ? DependencyBuild.built()
                    : DependencyBuild.failed(outcome, "lookup charts.example.com: no such host");
            }

            @Override
            public Map<String, ResourceIcon> icons() {
                return plain.icons();
            }
        }, NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, List.of("apps"), null)), null, null, null, null, null, null).withBuildDependencies(build));

        final DeploymentOutcome result = service.prepare(workspace, dir.resolve("checkouts"), false);

        final List<String> missing = result.findings().stream().filter(finding -> finding.category()
            == SystemFinding.Category.CHART_DEPENDENCY_MISSING).map(SystemFinding::message).toList();
        if (!build) {
            assertThat(fetched).isEmpty();
            assertThat(missing).hasSize(1);
        } else if (outcome == DependencyBuild.Outcome.BUILT) {
            // two environments, one chart: fetched once, then rendered with the dependencies
            assertThat(fetched).hasSize(1);
            assertThat(fetched.getFirst()).endsWith(Path.of("charts/order"));
            assertThat(missing).isEmpty();
        } else {
            assertThat(fetched).hasSize(1);
            assertThat(missing).singleElement().asString()
                .contains("fetching them failed (unreachable: lookup charts.example.com: no such host)");
        }
    }

    @Test
    @DisplayName("reports each missing dependency of a chart once with chart, dependency and version, rendered or not")
    void shouldReportMissingDependencies() throws IOException {
        final DeploymentAnalysisPort plain = analysis(List.of(definition("order-test", "main", "shop-test"),
            definition("order-prod", "main", "shop-prod")));
        final List<RenderResult.Dependency> omitted = List.of(new RenderResult.Dependency("postgresql", "12.1.0",
            "https://charts.example.com"), new RenderResult.Dependency("cache", null, null));
        final DeploymentService service = new DeploymentService(sources(copy()), new DeploymentAnalysisPort() {
            @Override
            public boolean available() {
                return true;
            }

            @Override
            public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
                return plain.definitions(files);
            }

            @Override
            public RenderResult render(final ChartRequest request) {
                // the second environment cannot be rendered without what the dependencies bring
                return ("shop-prod".equals(request.namespace()) ? RenderResult.failed(RenderResult.Failure.FAILED,
                    "missing template") : plain.render(request)).withOmitted(omitted);
            }

            @Override
            public Map<String, ResourceIcon> icons() {
                return plain.icons();
            }
        }, NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, List.of("apps"), null)), null, null, null, null, null, null));

        final DeploymentOutcome outcome = service.prepare(workspace, dir.resolve("checkouts"), false);

        assertThat(outcome.deployment().deliveries()).extracting(Delivery::rendering)
            .containsExactlyInAnyOrder(Delivery.Rendering.RENDERED, Delivery.Rendering.NOT_RENDERED);
        assertThat(outcome.findings()).filteredOn(finding -> finding.category()
            == SystemFinding.Category.CHART_DEPENDENCY_MISSING).extracting(SystemFinding::message).containsExactly(
                "The chart charts/order at main of " + REPO + " depends on the chart postgresql 12.1.0 from "
                    + "https://charts.example.com, which is not in its folder charts/; it is rendered without it. Run helm dependency build in the folder "
                    + "of the chart beforehand, then dddlens renders the dependencies along",
                "The chart charts/order at main of " + REPO + " depends on the chart cache, which is not in its "
                    + "folder charts/; it is rendered without it. Run helm dependency build in the folder of the chart "
                    + "beforehand, then dddlens renders the dependencies along");
        assertThat(outcome.findings()).extracting(SystemFinding::category)
            .contains(SystemFinding.Category.DEPLOYMENT_NOT_RENDERED);
    }

    @Test
    @DisplayName("reports deliveries without a loaded extension as a finding with the reason, without stopping the run")
    void shouldReportMissingExtensionWithReason() throws IOException {
        final DeploymentAnalysisPort missing = new DeploymentAnalysisPort() {
            @Override
            public boolean available() {
                return false;
            }

            @Override
            public String unavailable() {
                return "the module dddlens-deployment cannot be resolved";
            }

            @Override
            public List<DeliveryDefinition> definitions(final DefinitionFiles files) {
                throw new AssertionError("no definitions without an extension");
            }

            @Override
            public RenderResult render(final ChartRequest request) {
                throw new AssertionError("no rendering without an extension");
            }

            @Override
            public Map<String, ResourceIcon> icons() {
                return Map.of();
            }
        };
        final DeploymentService service = new DeploymentService(sources(copy()), missing, NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, List.of("apps"), null)), null, null, null, null, null, null));

        final DeploymentOutcome outcome = service.prepare(workspace, dir.resolve("checkouts"), false);

        assertThat(outcome.deployment().deliveries()).isEmpty();
        assertThat(outcome.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(SystemFinding.Category.DEPLOYMENT_NOT_RENDERED);
            assertThat(finding.message()).isEqualTo("The workspace names deliveries, but no extension for deliveries"
                + " is loaded: the module dddlens-deployment cannot be resolved");
        });
    }

    @Test
    @DisplayName("reports a missing branch of a chart without rendering, leaves a workspace without deliveries alone")
    void shouldReportMissingBranch() throws IOException {
        final DeploymentService service = new DeploymentService(sources(copy()), analysis(List.of(
            definition("order-dev", "missing", "shop-dev"))), NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, null, null)), null, null, null, null, null, null));

        final DeploymentOutcome outcome = service.prepare(workspace, dir.resolve("checkouts"), false);

        assertThat(rendered).isEmpty();
        assertThat(outcome.deployment().deliveries()).singleElement().extracting(Delivery::rendering)
            .isEqualTo(Delivery.Rendering.NOT_IN_WORKSPACE);
        assertThat(outcome.findings()).extracting(SystemFinding::category)
            .contains(SystemFinding.Category.DEPLOYMENT_REFERENCE_MISSING);
        final SystemModel untouched = new SystemModel(null, null, null, null, null, null, null, null);
        assertThat(service.apply(workspace(DeploymentSettings.NONE), untouched)).isSameAs(untouched);
    }

    @Test
    @DisplayName("renders a file of plain manifests named as chart and links its resources into its folder")
    void shouldRenderPlainManifestFile() throws IOException {
        final Path copy = copy();
        Files.createDirectories(copy.resolve("mesh"));
        Files.writeString(copy.resolve("mesh/rules.yaml"), "kind: Deployment\n", StandardCharsets.UTF_8);
        final DeploymentService service = new DeploymentService(sources(copy), analysis(List.of()), NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, null, List.of(new DeploymentSettings.ChartSetting("mesh/rules.yaml", List.of(
                new DeploymentSettings.ChartEnvironment("mesh", "shop-mesh", List.of())))))), null, null, null,
            null, null, null));

        final DeploymentOutcome outcome = service.prepare(workspace, dir.resolve("checkouts"), false);

        assertThat(rendered).singleElement().satisfies(request -> assertThat(request.chart())
            .isEqualTo(copy.resolve("mesh/rules.yaml")));
        assertThat(outcome.findings()).extracting(SystemFinding::category)
            .doesNotContain(SystemFinding.Category.DEPLOYMENT_REFERENCE_MISSING);
        final Delivery delivery = outcome.deployment().deliveries().getFirst();
        assertThat(delivery.rendering()).isEqualTo(Delivery.Rendering.RENDERED);
        assertThat(delivery.chart().file("rules.yaml")).isEqualTo("mesh/rules.yaml");
        assertThat(new Delivery.ChartSource(REPO, null, null, null, "charts/order", null, null, null)
            .file("templates/deployment.yaml")).isEqualTo("charts/order/templates/deployment.yaml");
        assertThat(new Delivery.ChartSource(REPO, null, null, null, "rules.yml", null, null, null)
            .file("rules.yml")).isEqualTo("./rules.yml");
    }

    @Test
    @DisplayName("counts a definition read from the paths and again through its parent once, with the parent")
    void shouldReadNestedDefinitionsOnce() throws IOException {
        final DeliveryDefinition root = new DeliveryDefinition("root", DeliveryDefinition.Kind.AGGREGATE, List.of(
            new DeliveryDefinition.Source(REPO, "main", "apps/children", List.of(), false, null)), "gitops", null,
            null, new DeliveryDefinition.Origin(REPO, "main", "apps/root.yaml", 1), null);
        final DeploymentService service = new DeploymentService(sources(copy()), analysis(List.of(root,
            definition("order-test", "main", "shop-test"))), NO_CATALOG);
        final Workspace workspace = workspace(new DeploymentSettings(List.of(new DeploymentSettings.Source(REPO,
            null, List.of("apps"), null)), null, null, null, null, null, null));

        final DeploymentOutcome outcome = service.prepare(workspace, dir.resolve("checkouts"), false);

        assertThat(outcome.deployment().definitions()).extracting(DeliveryDefinition::name, DeliveryDefinition::parent)
            .containsExactly(tuple("root", null), tuple("order-test", "root"));
        assertThat(rendered).hasSize(1);
    }

    @Test
    @DisplayName("reads the catalogue file of an application and assigns its component")
    void shouldReadCatalogue() throws IOException {
        Files.createDirectories(dir.resolve("order"));
        Files.writeString(dir.resolve("order/catalog-info.yaml"), "kind: Component", StandardCharsets.UTF_8);
        final CatalogPort catalog = (file, text) -> List.of(new CatalogEntry(CatalogEntry.Kind.COMPONENT,
            "order-service", null, null, "team-a", null, null, null, null, null, null, null, null, null, file));
        final DeploymentService service = new DeploymentService(sources(copy()), analysis(List.of()), catalog);
        final Application order = new Application("order", "1.0", List.of(ArtifactCoordinate.parse("g:order")),
            null, dir.resolve("order/dddlens.yaml"), new OutputLocation(dir.resolve("out/order"), false), null,
            false, null, null, new ProjectSource(dir.resolve("order"), null, null, SourceSelection.AUTO));
        final Workspace workspace = new Workspace(dir.resolve("dddlens-workspace.yaml"), List.of(order))
            .withDeployment(new DeploymentSettings(null, null, null, null, null, List.of("missing.yaml"), null));

        final DeploymentOutcome outcome = service.prepare(workspace, null, true);

        assertThat(outcome.catalog().component("order")).hasValueSatisfying(entry ->
            assertThat(entry).extracting(CatalogEntry::owner, CatalogEntry::file)
                .containsExactly("team-a", "order/catalog-info.yaml"));
        assertThat(outcome.deployment().isEmpty()).isTrue();
        assertThat(fetched).isEmpty();
        assertThat(outcome.findings()).extracting(SystemFinding::category)
            .containsExactly(SystemFinding.Category.CATALOG_REFERENCE_MISSING);
        // paths shown relative to the folder of the workspace file, so that no local folder shows
        assertThat(outcome.findings().getFirst().subject()).isEqualTo("missing.yaml");
    }

    @Test
    @DisplayName("follows locations of the catalogue given as web addresses into the fetched repository")
    void shouldFollowLocationsByWebAddress() throws IOException {
        Files.createDirectories(dir.resolve("order"));
        Files.writeString(dir.resolve("order/catalog-info.yaml"), "kind: Location", StandardCharsets.UTF_8);
        final Path copy = copy();
        Files.writeString(copy.resolve("apis.yaml"), "kind: API", StandardCharsets.UTF_8);
        final CatalogPort catalog = (file, text) -> text.contains("Location") ? List.of(new CatalogEntry(
            CatalogEntry.Kind.LOCATION, "more", null, null, null, null, null, null, null, null, null, null, null,
            List.of("https://github.com/example/catalog/blob/main/apis.yaml",
                "https://github.com/example/catalog/blob/missing/apis.yaml",
                "https://wiki.example.com/catalog.yaml",
                "https://git.example.com/projects/SHOP/repos/catalog/browse/apis.yaml"), file, 1))
            : List.of(new CatalogEntry(CatalogEntry.Kind.API, "orders-api", null, null, null, null, null, null,
                null, null, null, null, null, null, file, 1));
        final DeploymentService service = new DeploymentService(sources(copy), analysis(List.of()), catalog);
        final Application order = new Application("order", "1.0", List.of(ArtifactCoordinate.parse("g:order")),
            null, dir.resolve("order/dddlens.yaml"), new OutputLocation(dir.resolve("out/order"), false), null,
            false, null, null, new ProjectSource(dir.resolve("order"), null, null, SourceSelection.AUTO));
        final Workspace workspace = new Workspace(dir.resolve("dddlens-workspace.yaml"), List.of(order))
            .withDeployment(new DeploymentSettings(null, List.of(new DeploymentSettings.RepositoryMapping(
                "https://github.com/example/", "https://mirror.example.com/")), null, null, null,
                List.of("order/catalog-info.yaml"), null));

        final DeploymentOutcome outcome = service.prepare(workspace, null, true);

        // the address is reached over the mapping; without a ref the default branch is fetched
        assertThat(fetched).containsExactly("https://mirror.example.com/catalog@main",
            "https://mirror.example.com/catalog@missing", "https://git.example.com/scm/shop/catalog.git@HEAD");
        assertThat(outcome.catalog().entries()).extracting(CatalogEntry::kind, CatalogEntry::name)
            .contains(tuple(CatalogEntry.Kind.API, "orders-api"));
        assertThat(outcome.findings()).extracting(SystemFinding::category, SystemFinding::subject)
            .containsExactly(tuple(SystemFinding.Category.CATALOG_REFERENCE_MISSING,
                "https://github.com/example/catalog/blob/missing/apis.yaml"),
                tuple(SystemFinding.Category.CATALOG_REFERENCE_MISSING, "https://wiki.example.com/catalog.yaml"));
        assertThat(outcome.findings().getFirst().message()).contains("no such branch",
            "deployments.repositories");
        assertThat(outcome.findings().get(1).message()).contains("deployments.catalogs");
    }
}
