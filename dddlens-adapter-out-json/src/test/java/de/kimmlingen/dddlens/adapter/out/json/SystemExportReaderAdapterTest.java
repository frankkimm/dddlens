package de.kimmlingen.dddlens.adapter.out.json;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.domain.diff.SystemDiff;
import de.kimmlingen.dddlens.domain.diff.SystemDiffService;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.json.ModelExportReaderAdapterTest.resource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SystemExportReaderAdapter")
class SystemExportReaderAdapterTest {

    private final SystemExportReaderAdapter reader = new SystemExportReaderAdapter();

    @Test
    @DisplayName("reads participants, connections and relationships")
    void shouldReadSystemExport() {
        final ExportedSystem system = reader.read(resource("system-current.json"), "now");

        assertThat(system.participants()).extracting(Participant::name)
            .containsExactly("bank", "order-adapters", "payment", "shop-frontend");
        assertThat(system.participants()).extracting(Participant::describe)
            .contains("application, analysed");
        assertThat(system.interfaceRelations()).hasSize(3).anySatisfy(link -> {
            assertThat(link.from()).isEqualTo("order-adapters");
            assertThat(link.interfaceType()).isEqualTo("com.example.payment.api.rest.PaymentApi");
            assertThat(link.source()).isEqualTo("derived");
        });
        assertThat(system.contextRelations()).hasSize(3).anySatisfy(link -> {
            assertThat(link.downstream()).isEqualTo("payment");
            assertThat(link.kind()).isEqualTo("conformist");
            assertThat(link.kindOrigin()).isEqualTo("declared");
        });
    }

    @Test
    @DisplayName("finds the differences between two versions of the overview")
    void shouldCompareTwoVersions() {
        final SystemDiff diff = new SystemDiffService().compare(reader.read(resource("system-before.json"), "a"),
            reader.read(resource("system-current.json"), "b"));

        assertThat(diff.participants()).singleElement().satisfies(change ->
            assertThat(change.name()).isEqualTo("shop-frontend"));
        assertThat(diff.addedRelations()).isOne();
        assertThat(diff.contextRelations()).hasSize(2);
    }

    @Test
    @DisplayName("rejects a newer format version")
    void shouldRejectNewerFormatVersion() {
        assertThatThrownBy(() -> reader.read("{\"formatVersion\": 7}", "next"))
            .isInstanceOf(DddlensException.class).hasMessageContaining("format version 7");
    }
}
