package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.diagram.VersionDisplay;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.ClassLinks;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.RelationDerivation;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Display options when completing diagrams")
class DisplayProfileRenderingTest {

    private static final DisplayProfile WITHOUT_LEGEND = new DisplayProfile(false, LegendLayout.HORIZONTAL, true,
        true, DisplayProfile.TOP_DOWN, OriginDisplay.NONE, VersionDisplay.NONE);

    private final RenderAdapter adapter = new RenderAdapter();

    @Test
    @DisplayName("adds the legend by default in nomnoml and PlantUML")
    void shouldAddTheLegendByDefault() {
        final Diagram completed = overview(DisplayProfile.DEFAULTS);

        assertThat(completed.nomnoml()).contains("[<LG> Legend |\n[<AR> AggregateRoot]\n[<R> Repository]\n]")
            .contains("#ranker: network-simplex");
        assertThat(completed.plantUml()).contains("legend top left");
        assertThat(adapter.complete(completed, environment())).isSameAs(completed);
    }

    @Test
    @DisplayName("leaves out the legend in nomnoml and PlantUML when it is switched off")
    void shouldLeaveOutTheLegend() {
        final Diagram completed = overview(WITHOUT_LEGEND);

        assertThat(completed.nomnoml()).doesNotContain("[<LG>").contains("[<AR> Order <<AggregateRoot>>");
        assertThat(completed.plantUml()).doesNotContain("legend").contains("class \"Order\"");
    }

    @Test
    @DisplayName("writes sequences with or without legend")
    void shouldWriteSequencesWithOrWithoutLegend() {
        final Sequence sequence = new Sequence();
        final String service = sequence.participant("s", "OrderService", "ApplicationService");
        sequence.start(service, "place()");
        final DiagramSpec spec = new DiagramSpec("sequence-place", DiagramKind.SEQUENCE, "Place", List.of());

        final Diagram with = adapter.complete(Diagram.of(spec, sequence), environment());
        final Diagram without = adapter.complete(Diagram.of(spec.withDisplay(WITHOUT_LEGEND), sequence),
            environment());

        assertThat(with.plantUml()).contains("legend top left");
        assertThat(without.plantUml()).doesNotContain("legend").contains("participant \"OrderService\"");
    }

    @Test
    @DisplayName("renders the domain picture with the layout of its specification")
    void shouldTakeTheLayoutOfTheSpecification() {
        final DiagramSpec spec = new DiagramSpec("model", DiagramKind.DOMAIN_MODEL, "Model", List.of());
        final DisplayProfile left = new DisplayProfile(true, LegendLayout.HORIZONTAL, true, true,
            DisplayProfile.AGGREGATES_LEFT, OriginDisplay.NONE, VersionDisplay.NONE);
        final var model = new de.kimmlingen.dddlens.domain.model.ArchitectureModel(new java.util.TreeMap<>(),
            new java.util.TreeMap<>(), null, null, null);

        final List<Diagram> topDown = adapter.render(model, List.of(spec), environment());
        final List<Diagram> framesLeft = adapter.render(model, List.of(spec.withDisplay(left)), environment());

        assertThat(topDown).singleElement().satisfies(d -> assertThat(d.nomnoml()).doesNotContain("#direction: right"));
        assertThat(framesLeft).singleElement().satisfies(d -> assertThat(d.nomnoml()).contains("#direction: right"));
    }

    private Diagram overview(final DisplayProfile display) {
        final TypeRef order = TypeRef.of("com.example.domain.Order");
        final TypeRef orders = TypeRef.of("com.example.domain.OrderRepository");
        final RoleSource source = RoleSource.of(RoleSourceKind.YAML_CLASS, "classes");
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>(Map.of(order, TypeInfo.of(order, TypeKind.CLASS),
            orders, new TypeInfo(orders, TypeKind.INTERFACE, null, null, null, List.of(new MethodInfo("save",
                List.of(order), TypeRef.of("void"), List.of())), null, null)));
        final TreeMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(Map.of(
            order, new ResolvedRoles(new ResolvedRole(RoleAssignment.of(order, Role.AGGREGATE_ROOT, source), null),
                null),
            orders, new ResolvedRoles(new ResolvedRole(RoleAssignment.of(orders, Role.REPOSITORY, source), null), null)));
        final ArchitectureModel model = new ArchitectureModel(types, roles, null, null, null);
        final ArchitectureModel related = new ArchitectureModel(types, roles,
            new RelationDerivation().derive(model, ClassLinks.none()), null, null);
        return adapter.render(related, List.of(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()).withDisplay(display)), environment()).getFirst();
    }

    private static RenderingEnvironment environment() {
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            null, null, null), new AnalysisInput(null, null), Path.of("out"));
    }
}
