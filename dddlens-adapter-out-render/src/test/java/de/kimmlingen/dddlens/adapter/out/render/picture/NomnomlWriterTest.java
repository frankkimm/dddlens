package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("NomnomlWriter")
class NomnomlWriterTest {

    private final NomnomlWriter writer = new NomnomlWriter();

    @Test
    @DisplayName("escapes square brackets, bars, semicolons and backslashes of a label with a backslash")
    void shouldWriteBracketsOfALabel() {
        assertThat(NomnomlWriter.escaped("[Checkout] Place Order")).isEqualTo("\\[Checkout\\] Place Order");
        assertThat(NomnomlWriter.escaped("a|b;c\\d")).isEqualTo("a\\|b\\;c\\\\d");
        assertThat(NomnomlWriter.escaped("dispatches")).isEqualTo("dispatches");
    }

    @Test
    @DisplayName("writes footer, header with legend styles, legend before all boxes, boxes, frames and edges")
    void shouldWriteADomainDiagram() {
        final String text = writer.write(Pictures.domain(false, LegendLayout.HORIZONTAL));

        assertThat(text).startsWith("// versions: dddlens 1.0\n#.AF:visual=frame align=left\n")
            .contains("#.DE:fill=#CCFFFF bold\n#.LG:fill=#FFFFFF italic\n#.LGS:fill=#FFFFFF\n#font:Helvetica\n")
            .contains("#direction:down\n").endsWith("\n").doesNotContain("Shop – Domain");
        assertThat(text).contains("""
            #background: transparent
            [<LG> Legend |
            [<LGS> Roles |
            [<E> Entity]
            [<AS> ApplicationService]
            ]
            [<LGS> Layers |
            in — Inbound port
            app — Application
            ]
            ]
            // !!! c.PlaceOrderCommand !!!
            [<DC> ⟦in:app⟧ PlaceOrderCommand <<DomainCommand>> ]
            [<AS> ⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>> |
            + OrderId execute(PlaceOrderCommand)
            ]
            [<AS> OrderService <<ApplicationService>> ]
            [<PP> OrderRepository <<PrimaryPort>> |
            |
            + void save(Order)
            ]
            [<AF> Order <<Model>>|
            [<E> Order <<Entity>> |
            lines: List<Line>
            ]
            [<VO> Line <<ValueObject>> ]
            [<E>Order <<Entity>>]  +-[<label> lines 0..*] - [<VO>Line <<ValueObject>>]
            ]
            [<DC>⟦in:app⟧ PlaceOrderCommand <<DomainCommand>>]  --[<label> <<is processed by>> \
            PlaceOrderHandler.execute] --> [<AS>⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>>]
            [<AS>⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>>]  -> [<PP>OrderRepository <<PrimaryPort>>]
            [<AS>OrderService <<ApplicationService>>]  --:> [<AS>⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>>]
            [<PP>OrderRepository <<PrimaryPort>>]  --[<label> <<provides>> find 0..1] --> [<AF> Order <<Model>>]
            """);
    }

    @Test
    @DisplayName("writes to the right with the edges outside the frames backwards when the frames are on the left")
    void shouldWriteEdgesOutsideFramesBackwardsWithFramesOnTheLeft() {
        final String text = writer.write(Pictures.domain(true, LegendLayout.HORIZONTAL));

        assertThat(text).contains("#direction: right\n")
            .contains("[<E>Order <<Entity>>]  +-[<label> lines 0..*] - [<VO>Line <<ValueObject>>]\n")
            .contains("[<AS>⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>>]  <--  [<label> <<is processed by>> "
                + "PlaceOrderHandler.execute]  --  [<DC>⟦in:app⟧ PlaceOrderCommand <<DomainCommand>>]\n")
            .contains("[<PP>OrderRepository <<PrimaryPort>>]  <-  [<AS>⟦in:app⟧ PlaceOrderUseCase "
                + "<<ApplicationService>>]\n")
            .contains("[<AS>⟦in:app⟧ PlaceOrderUseCase <<ApplicationService>>]  <:--  [<AS>OrderService "
                + "<<ApplicationService>>]\n");
    }

    @Test
    @DisplayName("separates the sections of a vertical legend")
    void shouldSeparateSectionsOfAVerticalLegend() {
        assertThat(writer.write(Pictures.domain(false, LegendLayout.VERTICAL)))
            .contains("[<AS> ApplicationService]\n]\n|\n[<LGS> Layers |\n");
    }

    @Test
    @DisplayName("writes adapter diagrams with blank lines, implementations from the interface and compositions")
    void shouldWriteAnAdapterDiagram() {
        final String text = writer.write(Pictures.adapter());

        assertThat(text).startsWith("#.CT:fill=#D5E8D4 bold\n").doesNotContain("#.LGS", "versions")
            .contains("#.ND:fill=#EAEAEA\n#.LG:fill=#FFFFFF italic\n#font: Helvetica\n");
        assertThat(text).endsWith("""
            #background: transparent
            [<LG> Legend |
            [<CT> Controller]
            ]

            [<API> OrdersApi <<Api>> ]
            [<CT> OrdersController <<Controller>> |
            service: S
            ]
            [<TB> orders <<Table>> |
            id
            ]

            [<API>OrdersApi <<Api>>]  <:-- [<CT>OrdersController <<Controller>>]
            [<CT>OrdersController <<Controller>>]  +- [<TB>orders <<Table>>]
            [<CT>OrdersController <<Controller>>]  -[<label> writes] -> [<TB>orders <<Table>>]
            """);
    }

    @Test
    @DisplayName("writes styles of hexagonal roles only when used, and no legend without entries")
    void shouldWriteConditionalStylesAndNoLegend() {
        final ClassDiagram diagram = new ClassDiagram(ClassDiagram.Family.ADAPTER, Layout.DOWN, List.of(
            new Box("p", "OrderPort", "SP", "SecondaryPort", null)));

        assertThat(writer.write(diagram)).contains("#.SP:fill=#FFE6CC bold\n#font: Helvetica")
            .doesNotContain("#.PP:", "[<LG>").endsWith("\n\n[<SP> OrderPort <<SecondaryPort>> ]\n\n");
    }
}
