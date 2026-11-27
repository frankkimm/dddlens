package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.context.ShopModel.CLOCK;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.LINE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDER;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDER_ID;
import static de.kimmlingen.dddlens.domain.context.ShopModel.common;
import static de.kimmlingen.dddlens.domain.context.ShopModel.declaration;
import static de.kimmlingen.dddlens.domain.context.ShopModel.model;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PartitionRelationDerivation")
class PartitionRelationDerivationTest {

    private final PartitionRelationDerivation derivation = new PartitionRelationDerivation();

    private static PartitionAssignments assignments(final PartitionDeclaration... declarations) {
        return new PartitionAssignmentService().assign(model(), "shop", PartitionKind.BOUNDED_CONTEXT,
            List.of(declarations)).assignments();
    }

    private static PartitionAssignments shop() {
        return assignments(declaration("Ordering", List.of(), List.of(ORDER), List.of()),
            declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK)),
            common("Shared", List.of("domain.common..")));
    }

    @Test
    @DisplayName("derives one relationship per pair from downstream to upstream and a shared kernel for the common part")
    void shouldDeriveRelationships() {
        final PartitionRelationDerivation.Result result = derivation.derive(model(), shop(), List.of());

        assertThat(result.relations()).extracting(relation -> relation.downstream() + "->" + relation.upstream())
            .containsExactly("Billing->Ordering", "Billing->Shared", "Ordering->Shared");
        assertThat(result.relations()).filteredOn(relation -> relation.upstream().equals("Shared"))
            .allSatisfy(relation -> assertThat(relation.kind()).isEqualTo(RelationKind.SHARED_KERNEL));
        assertThat(result.relations().getFirst()).satisfies(relation -> {
            assertThat(relation.kind()).isNull();
            assertThat(relation.declared()).isFalse();
            assertThat(relation.evidence()).anySatisfy(evidence -> {
                assertThat(evidence.from()).isEqualTo(INVOICE);
                assertThat(evidence.to()).isEqualTo(ORDER_ID);
                assertThat(evidence.kind()).isEqualTo(UsageEvidence.Kind.FIELD);
            });
            assertThat(PartitionRelationDerivation.pairs(relation)).isEqualTo(2);
        });
        assertThat(result.findings()).isEmpty();
        assertThat(result.errors()).isEmpty();
    }

    @Test
    @DisplayName("applies a declared kind and reports a declared relationship without use")
    void shouldApplyDeclaredKinds() {
        final PartitionRelationDerivation.Result result = derivation.derive(model(), shop(), List.of(
            new DeclaredPartitionRelation("Billing", "Ordering", RelationKind.CUSTOMER_SUPPLIER, null),
            new DeclaredPartitionRelation("Ordering", "Billing", RelationKind.CONFORMIST, null)));

        assertThat(result.relations()).filteredOn(relation -> relation.downstream().equals("Billing")
            && relation.upstream().equals("Ordering")).singleElement().satisfies(relation -> {
                assertThat(relation.kind()).isEqualTo(RelationKind.CUSTOMER_SUPPLIER);
                assertThat(relation.declared()).isTrue();
                assertThat(relation.declaredOnly()).isFalse();
            });
        assertThat(result.relations()).filteredOn(InternalPartitionRelation::declaredOnly).singleElement()
            .satisfies(relation -> assertThat(relation.evidence()).isEmpty());
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.PARTITION_RELATION_UNUSED);
            assertThat(finding.arguments()).containsExactly("Ordering", "Billing");
        });
    }

    @Test
    @DisplayName("reports parts that use each other once")
    void shouldReportMutualUse() {
        final PartitionAssignments assignments = assignments(declaration("Ordering", List.of(), List.of(ORDER),
            List.of()), declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK, LINE)),
            common("Shared", List.of("domain.common..")));

        final PartitionRelationDerivation.Result result = derivation.derive(model(), assignments, List.of());

        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.PARTITION_MUTUAL_DEPENDENCY);
            assertThat(finding.arguments()).containsExactly("Billing", "Ordering");
        });
    }

    @Test
    @DisplayName("rejects declared relationships with unknown parts and derives nothing without declared parts")
    void shouldRejectUnknownParts() {
        final PartitionRelationDerivation.Result unknown = derivation.derive(model(), shop(), List.of(
            new DeclaredPartitionRelation("Billing", "Shipping", RelationKind.CONFORMIST, "line 9, column 5")));
        final PartitionRelationDerivation.Result implicit = derivation.derive(model(), PartitionAssignments
            .implicit("shop"), List.of());

        assertThat(unknown.errors()).containsExactly("contextRelations at line 9, column 5: unknown part Shipping");
        assertThat(unknown.relations()).isEmpty();
        assertThat(implicit.relations()).isEmpty();
        assertThat(implicit.errors()).isEmpty();
    }
}
