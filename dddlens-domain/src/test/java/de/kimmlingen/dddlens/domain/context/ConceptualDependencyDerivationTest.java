package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.context.ShopModel.CLOCK;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICE_ID;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICING;
import static de.kimmlingen.dddlens.domain.context.ShopModel.MONEY;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDER;
import static de.kimmlingen.dddlens.domain.context.ShopModel.STATUS;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PRICING;
import static de.kimmlingen.dddlens.domain.context.ShopModel.common;
import static de.kimmlingen.dddlens.domain.context.ShopModel.declaration;
import static de.kimmlingen.dddlens.domain.context.ShopModel.model;
import static de.kimmlingen.dddlens.domain.context.ShopModel.type;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConceptualDependencyDerivation")
class ConceptualDependencyDerivationTest {

    private final ConceptualDependencyDerivation derivation = new ConceptualDependencyDerivation();

    private static ForeignConcept concept(final String owner, final TypeRef... types) {
        return new ForeignConcept(owner, new TreeSet<>(List.of(types)), null, "line 4, column 5");
    }

    private static PartitionAssignments shop() {
        return new PartitionAssignmentService().assign(model(), "shop", PartitionKind.BOUNDED_CONTEXT, List.of(
            declaration("Ordering", List.of(), List.of(ORDER), List.of()),
            declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK)),
            common("Shared", List.of("domain.common..")))).assignments();
    }

    @Test
    @DisplayName("groups the users of foreign concepts by owner and part and reports unused concepts")
    void shouldDeriveDependenciesPerPart() {
        final ConceptualDependencyDerivation.Result result = derivation.derive(model(), shop(), List.of(
            concept("currency", MONEY), concept("invoicing", INVOICE_ID), concept("shipping", STATUS)));

        assertThat(result.dependencies()).extracting(dependency -> dependency.owner() + "/" + dependency
            .partition()).containsExactly("currency/Billing", "currency/Ordering", "invoicing/Billing");
        assertThat(result.dependencies()).filteredOn(dependency -> dependency.partition().equals("Ordering"))
            .singleElement().satisfies(dependency -> assertThat(dependency.usedBy()).contains(ORDER, PRICING)
                .doesNotContain(MONEY));
        assertThat(result.dependencies().getLast()).satisfies(dependency -> {
            assertThat(dependency.concepts()).containsExactly(INVOICE_ID);
            assertThat(dependency.usedBy()).containsExactly(INVOICING, INVOICE);
        });
        assertThat(result.findings()).singleElement().satisfies(finding -> {
            assertThat(finding.category()).isEqualTo(FindingCategory.FOREIGN_CONCEPT_UNUSED);
            assertThat(finding.type()).isEqualTo(STATUS);
        });
    }

    @Test
    @DisplayName("names no part for an application without declared parts")
    void shouldDeriveForWholeApplication() {
        final ConceptualDependencyDerivation.Result result = derivation.derive(model(), PartitionAssignments
            .implicit("shop"), List.of(concept("currency", MONEY)));

        assertThat(result.dependencies()).singleElement().satisfies(dependency -> {
            assertThat(dependency.partition()).isNull();
            assertThat(ConceptualDependencyDerivation.ownerOf(List.of(concept("currency", MONEY)), MONEY))
                .contains("currency");
        });
    }

    @Test
    @DisplayName("rejects unknown types and types with two owners")
    void shouldRejectContradictions() {
        final TypeRef unknown = type("domain.Unknown");

        final ConceptualDependencyDerivation.Result result = derivation.derive(model(), shop(), List.of(
            concept("currency", MONEY, unknown), concept("payment", MONEY)));

        assertThat(result.errors()).containsExactly(
            "foreignConcepts currency at line 4, column 5: unknown type " + unknown.qualifiedName(),
            "foreignConcepts payment at line 4, column 5: " + MONEY.qualifiedName()
                + " is already a concept of currency");
        assertThat(result.dependencies()).isEmpty();
        assertThat(derivation.derive(model(), shop(), List.of()).dependencies()).isEmpty();
    }
}
