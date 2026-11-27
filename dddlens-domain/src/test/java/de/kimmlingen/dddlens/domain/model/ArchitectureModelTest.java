package de.kimmlingen.dddlens.domain.model;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ArchitectureModel")
class ArchitectureModelTest {

    private static final Finding UNASSIGNED = Finding.of(FindingCategory.UNASSIGNED_IN_SCOPE,
        TypeRef.of("com.example.Order"), "com.example.Order");

    private static final Finding REJECTED = Finding.of(FindingCategory.AMBIGUOUS_RULES, null, "Order", "two rules");

    @Test
    @DisplayName("adds further findings without changing the original model and drops duplicates")
    void shouldAddFindings() {
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null,
            new TreeSet<>(List.of(UNASSIGNED)), null);

        final ArchitectureModel extended = model.withFindings(List.of(REJECTED, UNASSIGNED));

        assertThat(model.findings()).containsExactly(UNASSIGNED);
        assertThat(model.hasErrors()).isFalse();
        assertThat(extended.findings()).containsExactlyInAnyOrder(UNASSIGNED, REJECTED);
        assertThat(extended.hasErrors()).isTrue();
        assertThat(extended.types()).isEqualTo(model.types());
        assertThat(extended.scope()).isEqualTo(model.scope());
    }

    @Test
    @DisplayName("keeps the findings when nothing is added")
    void shouldKeepFindingsWithoutAdditions() {
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null,
            new TreeSet<>(List.of(UNASSIGNED)), null);

        assertThat(model.withFindings(List.of()).findings()).containsExactly(UNASSIGNED);
    }

    @Test
    @DisplayName("carries the adapters at the edges and keeps them when findings are added")
    void shouldCarryAdapters() {
        final ArchitectureModel model = new ArchitectureModel(new TreeMap<>(), new TreeMap<>(), null, null, null);
        final AdapterModel adapters = AdapterModel.empty()
            .withForeignKeys(List.of(new ForeignKey("fk", "order_line", "order_id", "orders", "id")));

        final ArchitectureModel extended = model.withAdapters(adapters);

        assertThat(model.adapters().isEmpty()).isTrue();
        assertThat(extended.adapters()).isEqualTo(adapters);
        assertThat(extended.withFindings(List.of(REJECTED)).adapters()).isEqualTo(adapters);
        assertThat(extended.withAdapters(null).adapters().isEmpty()).isTrue();
    }
}
