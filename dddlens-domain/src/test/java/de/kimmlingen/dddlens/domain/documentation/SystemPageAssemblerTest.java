package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ChannelRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.InterfaceRelation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.SystemParticipant;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SystemPageAssembler")
class SystemPageAssemblerTest {

    private static final PageHeader HEADER = new PageHeader("shop", null, null, "0.1.0");

    private final SystemPageAssembler assembler = new SystemPageAssembler();

    @Test
    @DisplayName("shows context, systems, relations, applications with their state, unused interfaces and findings")
    void shouldShowAllSections() {
        final Page page = assembler.assemble(input(List.of(new SystemPageInput.ApplicationEntry("orders", "1.0",
            "orders", null), new SystemPageInput.ApplicationEntry("billing", "2.0", "billing", "build failed"))));

        assertThat(page.id()).isEqualTo("index");
        assertThat(page.title()).isEqualTo(Text.of(TextKey.PAGE_SYSTEM, "shop"));
        assertThat(page.contents()).containsExactly(SectionId.CONTEXT, SectionId.SYSTEMS, SectionId.RELATIONS,
            SectionId.APPLICATIONS, SectionId.UNUSED_INTERFACES, SectionId.SYSTEM_FINDINGS);
        assertThat(section(page, SectionId.CONTEXT).blocks()).hasSize(2);
        final List<Cell> bank = table(page, SectionId.SYSTEMS).rows().get(0);
        assertThat(bank.get(0).text().literal()).isEqualTo("bank");
        assertThat(bank.get(3).text().key()).isEqualTo(TextKey.STATE_PLANNED);
        final List<List<Cell>> relations = table(page, SectionId.RELATIONS).rows();
        assertThat(relations).hasSize(2);
        assertThat(relations.get(1).get(2).text().literal()).isEqualTo("orders.placed");
        assertThat(relations.get(0).get(5).text().key()).isEqualTo(TextKey.ORIGIN_DECLARED);
        final List<List<Cell>> applications = table(page, SectionId.APPLICATIONS).rows();
        assertThat(applications.get(0).get(0).link()).isEqualTo("page:billing");
        assertThat(applications.get(0).get(2).text()).isEqualTo(Text.of(TextKey.STATE_FAILED, "build failed"));
        assertThat(applications.get(1).get(2).text().key()).isEqualTo(TextKey.STATE_DOCUMENTED);
        assertThat(table(page, SectionId.UNUSED_INTERFACES).rows().get(0).get(2).text().key())
            .isEqualTo(TextKey.CONSUMER_UNDETERMINED);
        assertThat(table(page, SectionId.SYSTEM_FINDINGS).rows().get(0).get(1).text().literal())
            .isEqualTo("interface-without-consumer");
    }

    @Test
    @DisplayName("shows the diagrams of the contract channels and links a contract channel of a relation to its diagram")
    void shouldShowContractChannels() {
        final SystemModel base = model();
        final SystemModel model = new SystemModel(base.participants(), base.interfaceRelations(), null,
            base.findings(), null, List.of(new ChannelRelation("orders", "billing", "orderEvents",
                new MessageChannel.Technology("JMS"), "Shop events#orderEvents", null,
                ChannelRelation.Basis.CONTRACT)));
        final Page page = assembler.assemble(new SystemPageInput("index", HEADER, model, List.of(), null, null, null,
            null, java.util.Map.of("Shop events#orderEvents", "SYSTEM:contract-channel-shop-events-orderevents")));

        assertThat(section(page, SectionId.CONTEXT).blocks()).singleElement().isEqualTo(new Block.DiagramRef(
            "SYSTEM:contract-channel-shop-events-orderevents", Text.of(TextKey.CAPTION_CONTRACT_CHANNEL,
                "orderEvents")));
        final Cell contract = table(page, SectionId.RELATIONS).rows().get(1).get(3);
        assertThat(contract.text().literal()).as("without a described channel its name").isEqualTo("orderEvents");
        assertThat(contract.link()).isEqualTo("diagram:SYSTEM:contract-channel-shop-events-orderevents");
        assertThat(de.kimmlingen.dddlens.domain.system.SystemContracts.diagramName("Shop events", "orderEvents"))
            .isEqualTo("contract-channel-shop-events-orderevents");
    }

    @Test
    @DisplayName("leaves out empty and unselected sections")
    void shouldLeaveOutEmptySections() {
        final Page empty = assembler.assemble(new SystemPageInput("index", HEADER, new SystemModel(null, null, null,
            null, null, null), null, null, null, null, null));
        final Page selected = assembler.assemble(new SystemPageInput("index", HEADER, model(), List.of(), null,
            "SYSTEM:context-map", null, EnumSet.of(SectionId.CONTEXT)));

        assertThat(empty.sections()).isEmpty();
        assertThat(selected.contents()).containsExactly(SectionId.CONTEXT);
    }

    private static SystemPageInput input(final List<SystemPageInput.ApplicationEntry> applications) {
        return new SystemPageInput("index", HEADER, model(), applications, List.of(new UnusedInterface("orders",
            "com.example.OrdersQueryApi", UnusedInterface.Certainty.CONSUMER_UNDETERMINED)), "SYSTEM:context-map",
            "SYSTEM:components", null);
    }

    private static SystemModel model() {
        return new SystemModel(List.of(new SystemParticipant.ExternalParticipant(new ExternalSystem("bank",
                ExternalSystem.Kind.PARTNER, "Pays", null, SystemStatus.PLANNED))),
            List.of(new InterfaceRelation(new InterfaceRelation.End("orders", TypeRef.of("com.example.BankClient")),
                new InterfaceRelation.End("bank", null), new InterfaceRelation.Declared(null))), null,
            List.of(SystemFinding.of(SystemFinding.Category.INTERFACE_WITHOUT_CONSUMER, "orders", "OrdersQueryApi",
                "orders offers OrdersQueryApi")), null,
            List.of(new ChannelRelation("orders", "billing", "orders.placed", new MessageChannel.Technology("JMS"))));
    }

    private static Section section(final Page page, final SectionId id) {
        return page.sections().stream().filter(section -> section.id() == id).findFirst().orElseThrow();
    }

    private static Block.Table table(final Page page, final SectionId id) {
        return (Block.Table) section(page, id).blocks().get(0);
    }
}
