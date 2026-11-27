package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.diff.SystemDiff.ContextRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ParticipantChange;
import de.kimmlingen.dddlens.domain.export.ExportedSystem;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.ContextLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("SystemDiffService")
class SystemDiffServiceTest {

    private static final Participant SHOP = new Participant("shop", "application", "analysed");
    private static final Participant PAYMENT = new Participant("payment", "application", "analysed");
    private static final Participant BANK = new Participant("bank", "external", "system");
    private static final InterfaceLink SHOP_TO_PAYMENT = new InterfaceLink("shop", "payment", "PaymentApi",
        "PaymentClient", "derived");
    private static final InterfaceLink PAYMENT_TO_BANK = new InterfaceLink("payment", "bank", null, "BankClient",
        "declared");

    private final SystemDiffService service = new SystemDiffService();

    @Test
    @DisplayName("names added and removed participants and those whose state changed")
    void shouldNameParticipantChanges() {
        final SystemDiff diff = service.compare(system("from", List.of(SHOP, BANK), List.of(), List.of()),
            system("to", List.of(new Participant("shop", "application", "not-analysed"), PAYMENT), List.of(),
                List.of()));

        assertThat(diff.participants()).extracting(ParticipantChange::name).containsExactly("bank", "payment",
            "shop");
        assertThat(diff.participants().get(0).after()).isNull();
        assertThat(diff.participants().get(1).before()).isNull();
        assertThat(diff.participants().get(2).after().state()).isEqualTo("not-analysed");
        assertThat(diff.total()).isEqualTo(3);
    }

    @Test
    @DisplayName("names added and removed connections, regardless of their source")
    void shouldNameConnectionChanges() {
        final InterfaceLink declaredNow = new InterfaceLink("shop", "payment", "PaymentApi", "PaymentClient",
            "declared");
        final SystemDiff diff = service.compare(
            system("from", List.of(SHOP, PAYMENT, BANK), List.of(SHOP_TO_PAYMENT, PAYMENT_TO_BANK), List.of()),
            system("to", List.of(SHOP, PAYMENT, BANK), List.of(declaredNow), List.of()));

        assertThat(diff.interfaceRelations()).singleElement().satisfies(change -> {
            assertThat(change.added()).isFalse();
            assertThat(change.link()).isEqualTo(PAYMENT_TO_BANK);
        });
        assertThat(diff.addedRelations()).isZero();
    }

    @Test
    @DisplayName("names added, removed and changed relationships, also a change between declared and suggested")
    void shouldNameRelationshipChanges() {
        final SystemDiff diff = service.compare(
            system("from", List.of(), List.of(), List.of(new ContextLink("shop", "payment", "conformist",
                "declared"), new ContextLink("payment", "bank", null, null))),
            system("to", List.of(), List.of(), List.of(new ContextLink("shop", "payment", "conformist", "suggested"),
                new ContextLink("shop", "bank", "anticorruption-layer", "suggested"))));

        assertThat(diff.contextRelations()).extracting(change -> change.link().downstream(),
            change -> change.link().upstream(), change -> change.before() == null, change -> change.after() == null)
            .containsExactly(tuple("payment", "bank", false, true), tuple("shop", "bank", true, false),
                tuple("shop", "payment", false, false));
        assertThat(diff.contextRelations().get(2).before().describeKind()).isEqualTo("conformist (declared)");
    }

    @Test
    @DisplayName("is empty for identical overviews")
    void shouldBeEmptyForIdenticalOverviews() {
        final ExportedSystem system = system("same", List.of(SHOP, PAYMENT), List.of(SHOP_TO_PAYMENT),
            List.of(new ContextLink("shop", "payment", "conformist", "declared")));

        final SystemDiff diff = service.compare(system, system);

        assertThat(diff.empty()).isTrue();
        assertThat(diff.from()).isEqualTo("same");
        assertThatIllegalArgumentException().isThrownBy(() -> new ParticipantChange("x", null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new ContextRelationChange(null, null));
    }

    private static ExportedSystem system(final String label, final List<Participant> participants,
            final List<InterfaceLink> links, final List<ContextLink> relationships) {
        return new ExportedSystem(label, 1, participants, links, relationships);
    }
}
