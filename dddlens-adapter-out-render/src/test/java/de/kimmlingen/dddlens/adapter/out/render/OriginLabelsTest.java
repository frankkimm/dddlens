package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.Box;
import de.kimmlingen.dddlens.adapter.out.render.picture.ClassDiagram;
import de.kimmlingen.dddlens.adapter.out.render.picture.Edge;
import de.kimmlingen.dddlens.adapter.out.render.picture.Frame;
import de.kimmlingen.dddlens.adapter.out.render.picture.Layout;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.diagram.VersionDisplay;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Abbreviations of layer and module")
class OriginLabelsTest {

    private static final List<String> NAMES = List.of("Order", "OrderRepository", "Line", "Unknown");

    private static final ClassDiagram PICTURE = new ClassDiagram(ClassDiagram.Family.DOMAIN, Layout.DOWN, List.of(
        new Frame("frame:Order", "Order", "AF", "Aggregate", List.of(
            new Box("Order", "Order", "AR", "AggregateRoot", List.of(List.of("id: OrderId"))))),
        new Box("OrderRepository", "OrderRepository", "R", "Repository", null),
        new Box("Line", "Line", "AS", "ApplicationService", null),
        new Box("Unknown", "Unknown", "X", "Thing", null),
        new Edge("OrderRepository", "Order", Edge.Kind.DEPENDS, "uses")));

    private static final ModuleRef DOMAIN = new ModuleRef("shop-domain", "dom");

    private static final ModuleRef APPLICATION = new ModuleRef("shop-application", "app");

    private static final Map<TypeRef, TypePlacement> PLACEMENTS = new TreeMap<>(Map.of(
        TypeRef.of("com.example.domain.Order"), new TypePlacement(Layer.DOMAIN, DOMAIN),
        TypeRef.of("com.example.application.port.out.OrderRepository"),
        new TypePlacement(Layer.OUTBOUND_PORT, APPLICATION),
        TypeRef.of("com.example.domain.Line"), new TypePlacement(Layer.DOMAIN, DOMAIN),
        TypeRef.of("com.example.application.Line"), new TypePlacement(Layer.APPLICATION, APPLICATION)));

    @Test
    @DisplayName("abbreviates known names; an ambiguous simple name and an unknown name get none")
    void shouldAbbreviateKnownNames() {
        final OriginLabels.Marks marks = new OriginLabels(PLACEMENTS, OriginDisplay.BOTH).marks(NAMES);

        assertThat(marks.byName()).containsOnly(Map.entry("Order", "d:dom"), Map.entry("OrderRepository", "out:app"));
        assertThat(marks.layers()).containsExactly(Layer.DOMAIN, Layer.OUTBOUND_PORT);
        assertThat(marks.modules()).containsExactly(APPLICATION, DOMAIN);
        assertThat(new OriginLabels(Map.of(), OriginDisplay.BOTH).marks(NAMES).byName()).isEmpty();
    }

    @Test
    @DisplayName("shows only the chosen part")
    void shouldShowOnlyTheChosenPart() {
        final OriginLabels.Marks layer = new OriginLabels(PLACEMENTS, OriginDisplay.LAYER).marks(NAMES);
        final OriginLabels.Marks module = new OriginLabels(PLACEMENTS, OriginDisplay.MODULE).marks(NAMES);

        assertThat(layer.byName()).containsEntry("Order", "d");
        assertThat(layer.modules()).isEmpty();
        assertThat(module.byName()).containsEntry("Order", "dom").as("the two types named Line differ in module")
            .doesNotContainKey("Line");
        assertThat(module.layers()).isEmpty();
    }

    @Test
    @DisplayName("finds types also by package-prefixed, binary and nested names, but never by an ambiguous name")
    void shouldFindFurtherLabels() {
        final Map<TypeRef, TypePlacement> placements = new TreeMap<>(PLACEMENTS);
        placements.put(TypeRef.of("com.example.adapter.in.command.OrdersController"),
            new TypePlacement(Layer.INBOUND_ADAPTER, null));
        placements.put(TypeRef.of("com.example.adapter.in.query.OrdersController"),
            new TypePlacement(Layer.INBOUND_ADAPTER, APPLICATION));
        placements.put(TypeRef.of("com.example.domain.Order$Item"), new TypePlacement(Layer.DOMAIN, DOMAIN));
        placements.put(TypeRef.of("com.example.domain.Basket$Line"), new TypePlacement(Layer.DOMAIN, DOMAIN));

        final OriginLabels.Marks marks = new OriginLabels(placements, OriginDisplay.BOTH).marks(List.of(
            "command.OrdersController", "query.OrdersController", "OrdersController", "Order$Item", "Item", "Line"));

        assertThat(marks.byName()).containsOnly(Map.entry("command.OrdersController", "a.in"),
            Map.entry("query.OrdersController", "a.in:app"), Map.entry("Order$Item", "d:dom"),
            Map.entry("Item", "d:dom"));
    }

    @Test
    @DisplayName("marks types of other parts in the diagram of one part, also without part in the display")
    void shouldMarkTypesOfOtherParts() {
        final PartRef ordering = new PartRef("Ordering", "ord");
        final PartRef billing = new PartRef("Billing", "bil");
        final Map<TypeRef, TypePlacement> placements = new TreeMap<>(Map.of(
            TypeRef.of("com.example.domain.Order"), new TypePlacement(Layer.DOMAIN, DOMAIN, ordering),
            TypeRef.of("com.example.application.port.out.OrderRepository"),
            new TypePlacement(Layer.OUTBOUND_PORT, APPLICATION, billing)));

        final OriginLabels.Marks marks = new OriginLabels(placements, OriginDisplay.BOTH, ordering).marks(NAMES);

        assertThat(marks.byName()).containsEntry("Order", "d:dom").containsEntry("OrderRepository", "out:app:bil");
        assertThat(marks.parts()).containsExactly(billing);
        assertThat(new OriginLabels(placements, OriginDisplay.NONE, ordering).marks(NAMES).byName())
            .containsOnly(Map.entry("OrderRepository", "bil"));
    }

    @Test
    @DisplayName("puts the abbreviations in front of boxes and edges and explains them in the legend")
    void shouldExplainTheAbbreviationsInTheLegend() {
        final Diagram horizontal = complete(LegendLayout.HORIZONTAL, VersionDisplay.NONE, null);
        final Diagram vertical = complete(LegendLayout.VERTICAL, VersionDisplay.NONE, null);

        assertThat(horizontal.nomnoml()).contains("[<AR> ⟦d:dom⟧ Order <<AggregateRoot>> |",
            "[<R>⟦out:app⟧ OrderRepository <<Repository>>]  --[<label> uses] --> [<AR>⟦d:dom⟧ Order "
                + "<<AggregateRoot>>]", "[<AS> Line <<ApplicationService>> ]", "[<AF> Order <<Aggregate>>|");
        assertThat(horizontal.nomnoml()).contains("""
            [<LG> Legend |
            [<LGS> Roles |
            [<AR> AggregateRoot]
            [<AS> ApplicationService]
            [<R> Repository]
            [<X> Thing]
            ]
            [<LGS> Layers |
            d — Domain
            out — Outbound port
            ]
            [<LGS> Modules |
            app — shop-application
            dom — shop-domain
            ]
            ]""").contains("#.LGS:fill=#FFFFFF");
        assertThat(vertical.nomnoml()).contains("]\n|\n[<LGS> Layers |");
        assertThat(horizontal.plantUml()).contains("<b>Legend</b>\n|= Roles |= Layers |= Modules |\n"
            + "|<#88FF88> AggregateRoot | d — Domain | app — shop-application |\n")
            .contains("class \"⟦d:dom⟧ Order\" as C_Order__Order <<AggregateRoot>> {")
            .contains("C_OrderRepository ..> C_Order__Order : uses");
        assertThat(vertical.plantUml()).contains("|= Roles |\n|<#88FF88> AggregateRoot |")
            .contains("|= Layers |\n| d — Domain |\n| out — Outbound port |\n|= Modules |");
    }

    @Test
    @DisplayName("writes the versions as footer, also without legend")
    void shouldWriteTheFooter() {
        final Provenance provenance = new Provenance("shop", "1.2.0", "0.2.0");
        final Diagram both = complete(LegendLayout.HORIZONTAL, VersionDisplay.BOTH, provenance);
        final DisplayProfile withoutLegend = new DisplayProfile(false, LegendLayout.HORIZONTAL, true, true,
            DisplayProfile.TOP_DOWN, OriginDisplay.NONE, VersionDisplay.DDDLENS);
        final Diagram dddlens = new PictureCompletion().complete(new DiagramSpec("overview",
            DiagramKind.DOMAIN_OVERVIEW, "Overview", List.of()).withDisplay(withoutLegend), PICTURE,
            environment(provenance), null);

        assertThat(both.nomnoml()).startsWith("// versions: shop 1.2.0 · dddlens 0.2.0\n");
        assertThat(both.plantUml()).contains("right footer shop 1.2.0 · dddlens 0.2.0\n@enduml");
        assertThat(dddlens.nomnoml()).startsWith("// versions: dddlens 0.2.0\n").doesNotContain("[<LG>", "⟦");
        assertThat(dddlens.plantUml()).contains("right footer dddlens 0.2.0").startsWith("@startuml\n!pragma graphattributes layout=dot; newrank=true;\ntitle Overview");
        assertThat(provenance.footer(true, false)).isEqualTo("shop 1.2.0");
        assertThat(new Provenance("shop", null, "0.2.0").footer(true, true)).isEqualTo("dddlens 0.2.0");
    }

    private static Diagram complete(final LegendLayout layout, final VersionDisplay versions,
            final Provenance provenance) {
        return new PictureCompletion().complete(new DiagramSpec("overview", DiagramKind.DOMAIN_OVERVIEW, "Overview",
            List.of()).withDisplay(new DisplayProfile(true, layout, true, true, DisplayProfile.TOP_DOWN,
                OriginDisplay.BOTH, versions)), PICTURE, environment(provenance), null);
    }

    private static RenderingEnvironment environment(final Provenance provenance) {
        return new RenderingEnvironment(new DddlensConfiguration(1, "com.example", null, null, null, null, null,
            null, null, null), new AnalysisInput(null, null), Path.of("out"), new TreeMap<>(PLACEMENTS), provenance);
    }
}
