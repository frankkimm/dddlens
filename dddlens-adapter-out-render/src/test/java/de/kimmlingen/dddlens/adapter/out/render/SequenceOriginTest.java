package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.Sequence;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Abbreviations in sequence diagrams")
class SequenceOriginTest {

    @Test
    @DisplayName("puts the abbreviation in front of participants that are classes and explains it in the legend")
    void shouldAbbreviateClassParticipants() {
        final Sequence sequence = new Sequence();
        final String handler = sequence.participant("com.example.application.PlaceOrderHandler", "PlaceOrderHandler",
            "ApplicationService");
        final String table = sequence.participant("table:orders", "orders", "Table");
        sequence.start(handler, "place()");
        sequence.call(handler, table, "insert");
        final SequencePlantUml.Style style = new SequencePlantUml.Style("Legend", "Roles", "Layers", "Modules",
            LegendLayout.HORIZONTAL, Map.of(TypeRef.of("com.example.application.PlaceOrderHandler"),
                new TypePlacement(Layer.APPLICATION, new ModuleRef("shop-application", "app"))), true, true,
            Layer::name, "shop 1.0 · dddlens 0.2.0");

        final String plantUml = SequencePlantUml.write(sequence, "Place order", style);

        assertThat(plantUml)
            .contains("participant \"⟦app:app⟧ PlaceOrderHandler\" as P1 <<ApplicationService>>")
            .contains("participant \"orders\" as P2 <<Table>>")
            .contains("|= Roles |= Layers |= Modules |")
            .contains("| app — Application | app — shop-application |")
            .contains("right footer shop 1.0 · dddlens 0.2.0");
        assertThat(sequence.participants().getFirst().type())
            .contains(TypeRef.of("com.example.application.PlaceOrderHandler"));
        assertThat(new Sequence.Participant("P9", "X", "Y").type()).isEmpty();
    }
}
