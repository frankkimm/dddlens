package de.kimmlingen.dddlens.adapter.out.render.picture;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ClassDiagram: invariants of the diagram model")
class ClassDiagramTest {

    @Test
    @DisplayName("finds boxes also in frames, in writing order, and changes them everywhere")
    void shouldFindAndChangeBoxesAlsoInFrames() {
        final ClassDiagram diagram = Pictures.domain(false, LegendLayout.HORIZONTAL);

        assertThat(diagram.boxes()).extracting(Box::id).containsExactly("c.PlaceOrderCommand",
            "c.PlaceOrderUseCase", "c.OrderService", "c.OrderRepository", "c.Order", "c.Line");
        assertThat(diagram.elements()).containsKeys("frame:c.Order", "c.Line").hasSize(7);
        assertThat(diagram.mapBoxes(box -> box.withMark("m")).boxes()).extracting(Box::mark).containsOnly("m");
    }

    @Test
    @DisplayName("rejects duplicate keys and edges to unknown boxes")
    void shouldRejectDuplicateKeysAndDanglingEdges() {
        final Box box = new Box("a", "A", "AS", "ApplicationService", null);

        assertThatThrownBy(() -> new ClassDiagram(ClassDiagram.Family.DOMAIN, null, List.of(box, box)))
            .hasMessage("key used twice: a");
        assertThatThrownBy(() -> new ClassDiagram(ClassDiagram.Family.DOMAIN, null,
            List.of(box, new Frame("a", "A", "AF", "Model", null))))
            .hasMessage("key used twice: a");
        assertThatThrownBy(() -> new ClassDiagram(ClassDiagram.Family.DOMAIN, null,
            List.of(box, new Edge("a", "b", Edge.Kind.CALLS, null))))
            .hasMessageStartingWith("edge to an unknown box or frame");
    }

    @Test
    @DisplayName("requires name, style and stereotype and drops trailing empty compartments")
    void shouldValidateBoxesAndDropTrailingEmptyCompartments() {
        assertThatThrownBy(() -> new Box("a", " ", "AS", "ApplicationService", null))
            .hasMessage("name must not be blank");
        assertThatThrownBy(() -> new Frame("f", "F", "", "Model", null)).hasMessage("style must not be blank");
        assertThat(new Box("a", "A", "AS", "X", List.of(List.of(), List.of("m"), List.of())).writtenCompartments())
            .containsExactly(List.of(), List.of("m"));
        assertThat(new Box("a", "A", "AS", "X", List.of(List.of(), List.of())).writtenCompartments()).isEmpty();
    }

    @Test
    @DisplayName("writes the cardinality after the label")
    void shouldWriteTheCardinalityAfterTheLabel() {
        assertThat(new Edge("a", "b", Edge.Kind.CONTAINS, "lines", Cardinality.MANY).text()).isEqualTo("lines 0..*");
        assertThat(new Edge("a", "b", Edge.Kind.CONTAINS, "total", Cardinality.OPTIONAL).text())
            .isEqualTo("total 0..1");
        assertThat(new Edge("a", "b", Edge.Kind.CALLS, null).text()).isEmpty();
        assertThat(Edge.Kind.IMPLEMENTS.head()).isEqualTo(Edge.End.TRIANGLE);
        assertThat(Edge.Kind.CONTAINS.tail()).isEqualTo(Edge.End.DIAMOND);
    }

    @Test
    @DisplayName("tells empty and divided legends")
    void shouldTellEmptyAndDividedLegends() {
        assertThat(Legend.NONE.isEmpty()).isTrue();
        final Legend roles = new Legend("L", null, List.of(new Legend.Role("AS", "ApplicationService")),
            List.of(new Legend.Section("Layers", List.of())), null);
        assertThat(roles.isEmpty()).isFalse();
        assertThat(roles.divided()).isFalse();
        assertThat(roles.layout()).isEqualTo(LegendLayout.HORIZONTAL);
        assertThat(Pictures.domain(false, LegendLayout.VERTICAL).legend().divided()).isTrue();
    }
}
