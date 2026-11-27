package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PlantUmlWriter")
class PlantUmlWriterTest {

    private final PlantUmlWriter writer = new PlantUmlWriter();

    @Test
    @DisplayName("writes title, colours, frames as packages, classes, edges, legend and footer")
    void shouldWriteADomainDiagram() {
        final String text = writer.write(Pictures.domain(false, LegendLayout.HORIZONTAL));

        assertThat(text).startsWith("@startuml\n!pragma graphattributes layout=dot; newrank=true;\ntitle Shop – Domain\nset separator none\n")
            .contains("  BackgroundColor<<PrimaryPort>> #D5E8D4\n").doesNotContain("SecondaryPort", "left to right")
            .endsWith("right footer dddlens 1.0\n@enduml\n");
        assertThat(text).contains("""
            }
            package "Order" as F_Order <<Model>> {
              class "Order" as C_Order__Order <<Entity>> {
                {field} lines: List<Line>
              }
              class "Line" as C_Order__Line <<ValueObject>>
              C_Order__Order *-- C_Order__Line : lines 0..*
            }
            class "⟦in:app⟧ PlaceOrderCommand" as C_PlaceOrderCommand <<DomainCommand>>
            class "⟦in:app⟧ PlaceOrderUseCase" as C_PlaceOrderUseCase <<ApplicationService>> {
              {field} + OrderId execute(PlaceOrderCommand)
            }
            class "OrderService" as C_OrderService <<ApplicationService>>
            class "OrderRepository" as C_OrderRepository <<PrimaryPort>> {
              --
              {method} +void save(Order)
            }
            C_PlaceOrderCommand ..> C_PlaceOrderUseCase : «is processed by» PlaceOrderHandler.execute
            C_PlaceOrderUseCase --> C_OrderRepository
            C_OrderService ..|> C_PlaceOrderUseCase
            C_OrderRepository ..> C_Order__Order : «provides» find 0..1
            legend top left
            <b>Legend</b>
            |= Roles |= Layers |
            |<#88AAFF> Entity | in — Inbound port |
            |<#EEE8D5> ApplicationService | app — Application |
            endlegend
            """);
    }

    @Test
    @DisplayName("writes left to right, outer edges backwards and the layout hint when the frames are on the left")
    void shouldWriteTheLayoutWithFramesOnTheLeft() {
        final String text = writer.write(Pictures.domain(true, LegendLayout.VERTICAL));

        assertThat(text).contains("left to right direction\n")
            .contains("  C_Order__Order *-left- C_Order__Line : lines 0..*\n")
            .contains("C_PlaceOrderUseCase <.. C_PlaceOrderCommand : «is processed by» PlaceOrderHandler.execute\n")
            .contains("C_OrderRepository <-- C_PlaceOrderUseCase\n")
            .contains("C_PlaceOrderUseCase <|.. C_OrderService\n")
            .contains("C_Order__Order <.. C_OrderRepository : «provides» find 0..1\n' layout hint\nlegend top left\n")
            .contains("|= Roles |\n|<#88AAFF> Entity |\n|<#EEE8D5> ApplicationService |\n|= Layers |\n");
    }

    @Test
    @DisplayName("orders frames by references, chains them invisibly and hangs loose classes on the first")
    void shouldOrderFramesAndAddHiddenEdges() {
        final ClassDiagram diagram = new ClassDiagram(ClassDiagram.Family.DOMAIN, "T", "",
            Layout.aggregatesLeft("hint"), List.of(
                new Frame("f:a", "A", "AF", "Model", List.of(new Box("a", "A", "VO", "ValueObject", null))),
                new Frame("f:b", "B", "AF", "Model", List.of(new Box("b2", "Other", "VO", "ValueObject", null))),
                new Box("s", "Service", "AS", "ApplicationService", null),
                new Box("t", "Lonely", "AS", "ApplicationService", null),
                new Edge("s", "f:b", Edge.Kind.DEPENDS, null)), Legend.NONE);

        final String text = writer.write(diagram);

        assertThat(text.indexOf("package \"B\"")).isLessThan(text.indexOf("package \"A\""));
        assertThat(text).contains("F_B <.. C_Service\n' hint\nF_B -[hidden]left- F_A\n"
            + "F_B -[hidden]-> C_Lonely\n@enduml").doesNotContain("legend");
    }

    @Test
    @DisplayName("writes implementations from the interface, compositions and a simple legend")
    void shouldWriteAnAdapterDiagram() {
        assertThat(writer.write(Pictures.adapter())).contains("""
            C_OrdersApi <|.. C_OrdersController
            C_OrdersController *-- C_orders
            C_OrdersController --> C_orders : writes
            legend top left
            |= Legend |
            |<#D5E8D4> Controller |
            endlegend
            @enduml
            """).doesNotContain("footer", "PrimaryPort");
    }

    @Test
    @DisplayName("leaves out boxes without compartments whose names PlantUML would misread")
    void shouldLeaveOutBoxesWithoutCompartmentsAndComplexNames() {
        final ClassDiagram diagram = new ClassDiagram(ClassDiagram.Family.ADAPTER, Layout.DOWN, List.of(
            new Box("a", "Map<K, V>", "AM", "ApiModel", null),
            new Box("b", "Box (x)", "AM", "ApiModel", List.of(List.of("f")))));

        assertThat(writer.write(diagram)).doesNotContain("Map<K, V>").contains("class \"Box (x)\" as C_Box__x_");
    }
}
