package de.kimmlingen.dddlens.application.testsupport;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.AdapterDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelSequenceDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.WovenSequenceDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramRenderingService;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramSelectionService;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.port.out.EnhancementPort;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Models, configurations and recording ports for tests of the rendering flow.
 */
public final class RenderingFixture {

    /** A type of the example model. */
    public static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    /** Calls of the ports in order, e.g. {@code enhance}, {@code domain}, {@code complete:overview}. */
    private final List<String> calls = new ArrayList<>();

    private RuntimeException domainFailure;

    /**
     * Creates a model with one type.
     *
     * @param role     role of the type
     * @param findings findings of the model
     * @return the model
     */
    public static ArchitectureModel model(final Role role, final Finding... findings) {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(ORDER, new ResolvedRoles(new ResolvedRole(new RoleAssignment(ORDER, role, RoleDetails.none(),
            RoleSource.of(RoleSourceKind.YAML_CLASS, "test")), List.of()), null));
        return new ArchitectureModel(types, roles, null, new TreeSet<>(List.of(findings)), null);
    }

    /**
     * Creates an error finding.
     *
     * @return the finding
     */
    public static Finding error() {
        return Finding.of(FindingCategory.MISSING_IDENTITY, ORDER, ORDER.qualifiedName());
    }

    /**
     * Creates an environment.
     *
     * @param sequences render sequence diagrams
     * @param adapters  render adapter diagrams
     * @return the environment with output directory {@code out/enhanced}
     */
    public static RenderingEnvironment environment(final boolean sequences, final boolean adapters) {
        return new RenderingEnvironment(configuration(sequences, adapters), new AnalysisInput(null, null),
            Path.of("out", "enhanced"));
    }

    /**
     * Creates a configuration.
     *
     * @param sequences render sequence diagrams
     * @param adapters  render adapter diagrams
     * @return the configuration without model export
     */
    public static DddlensConfiguration configuration(final boolean sequences, final boolean adapters) {
        return configuration(sequences, adapters, new DddlensConfiguration.OutputConfig(null, null, null, null, null,
            null, null, null, false));
    }

    /**
     * Creates a configuration with output options.
     *
     * @param sequences render sequence diagrams
     * @param adapters  render adapter diagrams
     * @param output    output options
     * @return the configuration
     */
    public static DddlensConfiguration configuration(final boolean sequences, final boolean adapters,
            final DddlensConfiguration.OutputConfig output) {
        final var diagrams = new DddlensConfiguration.DiagramsConfig(true, false, null, null, adapters, sequences,
            null);
        final var adapterConfig = adapters
            ? new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, "adapter.out..", null, null, null)
            : null;
        return new DddlensConfiguration(1, "com.example", null, null, null, null, null, adapterConfig, diagrams,
            output);
    }

    /**
     * Lets the domain diagram port fail.
     *
     * @param failure the error to throw
     * @return this fixture
     */
    public RenderingFixture failingSequences(final RuntimeException failure) {
        this.domainFailure = failure;
        return this;
    }

    /**
     * Tells whether the sequences fail, so that a test can ask for them.
     *
     * @return {@code true} with a failure set
     */
    public boolean failsSequences() {
        return domainFailure != null;
    }

    /**
     * Returns the recorded calls.
     *
     * @return calls in order
     */
    public List<String> calls() {
        return List.copyOf(calls);
    }

    /**
     * Creates the service with recording ports.
     *
     * @return the service
     */
    public DiagramRenderingService service() {
        final EnhancementPort enhancement = (plan, model, environment) -> calls.add("enhance");
        final WovenSequenceDiagramPort woven = (model, environment) -> {
            calls.add("wovenSequences");
            if (domainFailure != null) {
                throw domainFailure;
            }
            return List.of(diagram("woven-sequence", DiagramKind.SEQUENCE));
        };
        final ModelSequenceDiagramPort fromModel = (model, environment) -> {
            calls.add("modelSequences");
            return List.of(diagram("model-sequence", DiagramKind.SEQUENCE));
        };
        final AdapterDiagramPort adapters = (model, environment) -> {
            calls.add("adapters");
            return List.of(diagram("adapter-in-overview", DiagramKind.ADAPTER_IN_OVERVIEW));
        };
        final DiagramRenderPort render = new DiagramRenderPort() {

            @Override
            public List<Diagram> render(final ArchitectureModel model, final List<DiagramSpec> specs,
                    final RenderingEnvironment environment) {
                calls.add("own");
                return specs.stream().map(RenderingFixture::diagram).toList();
            }

            @Override
            public Diagram complete(final Diagram diagram, final RenderingEnvironment environment) {
                calls.add("complete:" + diagram.spec().id());
                return diagram.withPlantUml("completed");
            }
        };
        return new DiagramRenderingService(new DiagramSelectionService(), enhancement, woven, fromModel,
            adapters, render);
    }

    private static Diagram diagram(final DiagramSpec spec) {
        return new Diagram(spec, "[" + spec.id() + "]", "", null);
    }

    private static Diagram diagram(final String id, final DiagramKind kind) {
        return diagram(new DiagramSpec(id, kind, id, List.of()));
    }
}
