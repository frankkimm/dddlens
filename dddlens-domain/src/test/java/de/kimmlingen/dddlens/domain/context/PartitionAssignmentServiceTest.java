package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.context.PartitionAssignment.Basis;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.context.ShopModel.CLOCK;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICES;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICE_ID;
import static de.kimmlingen.dddlens.domain.context.ShopModel.INVOICING;
import static de.kimmlingen.dddlens.domain.context.ShopModel.LINE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.MONEY;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDER;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDERS;
import static de.kimmlingen.dddlens.domain.context.ShopModel.ORDER_ID;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PLACE;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PLACE_COMMAND;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PLACED;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PLACE_HANDLER;
import static de.kimmlingen.dddlens.domain.context.ShopModel.PRICING;
import static de.kimmlingen.dddlens.domain.context.ShopModel.STATUS;
import static de.kimmlingen.dddlens.domain.context.ShopModel.common;
import static de.kimmlingen.dddlens.domain.context.ShopModel.declaration;
import static de.kimmlingen.dddlens.domain.context.ShopModel.model;
import static de.kimmlingen.dddlens.domain.context.ShopModel.type;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PartitionAssignmentService")
class PartitionAssignmentServiceTest {

    private final PartitionAssignmentService service = new PartitionAssignmentService();

    private PartitionAssignmentService.Result assign(final PartitionDeclaration... declarations) {
        return service.assign(model(), "shop", PartitionKind.BOUNDED_CONTEXT, List.of(declarations));
    }

    private static List<PartitionDeclaration> shop() {
        return List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of()),
            declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK)),
            common("Shared", List.of("domain.common..")));
    }

    @Test
    @DisplayName("gives an application without declaration one implicit part and no finding")
    void shouldCreateImplicitPart() {
        final PartitionAssignmentService.Result result = service.assign(model(), "shop", PartitionKind.AREA,
            List.of());

        assertThat(result.assignments().declared()).isFalse();
        assertThat(result.assignments().partitions()).singleElement().satisfies(partition -> {
            assertThat(partition.name()).isEqualTo("shop");
            assertThat(partition.implicit()).isTrue();
        });
        assertThat(result.findings()).isEmpty();
        assertThat(PartitionAssignments.implicit("").partitions().getFirst().name()).isEqualTo("application");
    }

    @Nested
    @DisplayName("through aggregates")
    class Aggregates {

        @Test
        @DisplayName("assigns frame, repository, use case with handler and command, and the domain service")
        void shouldAssignFrameAndUseCases() {
            final PartitionAssignmentService.Result result = service.assign(model(), "shop",
                PartitionKind.BOUNDED_CONTEXT, shop());

            final PartitionAssignments assignments = result.assignments();
            assertThat(List.of(ORDER, ORDER_ID, LINE, ORDERS, PLACE, PLACE_HANDLER, PLACE_COMMAND, PRICING))
                .allSatisfy(type -> assertThat(assignments.partitionOf(type)).as(type.simpleName())
                    .contains("Ordering"));
            assertThat(List.of(INVOICE, INVOICE_ID, INVOICES, INVOICING))
                .allSatisfy(type -> assertThat(assignments.partitionOf(type)).as(type.simpleName())
                    .contains("Billing"));
            assertThat(assignments.partitionOf(MONEY)).contains("Shared");
            assertThat(assignments.partitionOf(PLACED)).as("event of the root").contains("Ordering");
            assertThat(assignments.byType().get(MONEY).basis()).as("the common candidate decides")
                .isEqualTo(Basis.PACKAGE);
            assertThat(assignments.byType().get(CLOCK)).satisfies(assignment -> {
                assertThat(assignment.basis()).isEqualTo(Basis.CLASS);
                assertThat(assignment.via()).isNull();
            });
            assertThat(assignments.byType().get(ORDER).via()).isEqualTo(ORDER.qualifiedName());
            assertThat(assignments.partitionOf(STATUS)).as("enums need no part").isEmpty();
            assertThat(result.findings()).isEmpty();
            assertThat(assignments.typesOf("Shared")).containsExactly(MONEY);
            assertThat(assignments.partitions()).extracting(Partition::abbreviation)
                .containsExactly("ord", "bil", "sha");
        }

        @Test
        @DisplayName("does not pull the identity of another aggregate into the frame")
        void shouldStopAtIdentityOfOtherAggregate() {
            final PartitionAssignmentService.Result result = assign(shop().toArray(PartitionDeclaration[]::new));

            assertThat(result.assignments().partitionOf(ORDER_ID)).contains("Ordering");
            assertThat(result.assignments().typesOf("Billing")).doesNotContain(ORDER_ID);
        }

        @Test
        @DisplayName("takes subtypes of frame members into the frame and ignores ports of several aggregates as evidence")
        void shouldFollowSubtypesAndIgnoreAmbiguousPorts() {
            final PartitionAssignmentService.Result result = service.assign(ShopModel.extended(), "shop",
                PartitionKind.BOUNDED_CONTEXT, shop());

            final PartitionAssignments assignments = result.assignments();
            assertThat(assignments.partitionOf(ShopModel.EXPRESS)).contains("Ordering");
            assertThat(assignments.partitionOf(ShopModel.REPORT)).as("follows its unambiguous repository")
                .contains("Ordering");
            assertThat(result.findings()).singleElement().satisfies(finding -> {
                assertThat(finding.category()).isEqualTo(FindingCategory.PARTITION_AMBIGUOUS);
                assertThat(finding.type()).isEqualTo(ShopModel.SALES);
            });
        }

        @Test
        @DisplayName("lets a domain service follow the types it uses even if a common package matches")
        void shouldLetDomainServiceFollowItsTypes() {
            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK)),
                common("Shared", List.of("domain..")));

            assertThat(result.assignments().byType().get(PRICING)).satisfies(assignment -> {
                assertThat(assignment.partition()).isEqualTo("Ordering");
                assertThat(assignment.basis()).isEqualTo(Basis.AGGREGATE);
            });
        }

        @Test
        @DisplayName("leaves a shared identity with the aggregate whose identity is shared")
        void shouldKeepSharedIdentityWithItsOwner() {
            final ArchitectureModel model = ShopModel.sharingIdentity();

            final PartitionAssignmentService.Result result = service.assign(model, "shop",
                PartitionKind.BOUNDED_CONTEXT, List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                    declaration("Delivery", List.of(), List.of(ShopModel.DELIVERY), List.of())));

            assertThat(result.assignments().partitionOf(ORDER_ID)).contains("Ordering");
            assertThat(result.assignments().partitionOf(ShopModel.DELIVERY)).contains("Delivery");
        }

        @Test
        @DisplayName("reports a value of two frames without common part as ambiguous")
        void shouldReportAmbiguousValue() {
            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                declaration("Billing", List.of(), List.of(INVOICE), List.of(CLOCK)));

            assertThat(result.findings()).filteredOn(finding -> finding.category()
                == FindingCategory.PARTITION_AMBIGUOUS).singleElement().satisfies(finding -> {
                    assertThat(finding.type()).isEqualTo(MONEY);
                    assertThat(finding.arguments()).contains("Billing, Ordering");
                });
            assertThat(result.assignments().partitionOf(MONEY)).isEmpty();
            assertThat(result.assignments().partitionOf(PRICING)).as("ambiguous types are no evidence")
                .contains("Ordering");
        }
    }

    @Nested
    @DisplayName("precedence and packages")
    class Precedence {

        @Test
        @DisplayName("lets classes win over aggregates and the more specific package win over the general one")
        void shouldApplyPrecedence() {
            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of("domain.."), List.of(ORDER), List.of()),
                declaration("Pricing", List.of(), List.of(), List.of(PRICING)),
                declaration("Common", List.of("domain.common.."), List.of(), List.of()),
                declaration("Rest", List.of(ShopModel.BASE + ".."), List.of(), List.of()));

            final PartitionAssignments assignments = result.assignments();
            assertThat(assignments.partitionOf(PRICING)).contains("Pricing");
            assertThat(assignments.partitionOf(INVOICE)).contains("Ordering");
            assertThat(assignments.byType().get(INVOICE).basis()).isEqualTo(Basis.PACKAGE);
            assertThat(assignments.byType().get(INVOICE).via()).isEqualTo(ShopModel.pattern("domain..")
                .expression());
            assertThat(assignments.partitionOf(CLOCK)).contains("Rest");
        }

        @Test
        @DisplayName("puts the types of a named module into its part, after aggregates and before packages")
        void shouldAssignByModule() {
            final SortedMap<TypeRef, TypePlacement> placements = new TreeMap<>();
            model().types().keySet().forEach(type -> placements.put(type, new TypePlacement(null, new ModuleRef(
                type.equals(INVOICE) || type.equals(INVOICES) ? "shop-billing" : "shop-orders", "m"))));
            final ArchitectureModel placed = model().withPlacements(placements);

            final PartitionAssignmentService.Result result = service.assign(placed, "shop",
                PartitionKind.BOUNDED_CONTEXT, List.of(
                    new PartitionDeclaration("Billing", null, false, null, null, null, null, null,
                        List.of("shop-billing"), null),
                    declaration("Ordering", List.of(ShopModel.BASE + ".."), List.of(ORDER), List.of())));

            assertThat(result.assignments().byType().get(INVOICES)).extracting(PartitionAssignment::partition,
                PartitionAssignment::basis, PartitionAssignment::via).containsExactly("Billing", Basis.MODULE,
                    "shop-billing");
            assertThat(result.assignments().byType().get(ORDER).basis()).isEqualTo(Basis.AGGREGATE);
            assertThat(result.assignments().partitionOf(CLOCK)).contains("Ordering");
        }

        @Test
        @DisplayName("lets a use case named under classes bring its command and its implementation")
        void shouldBringRelatedTypesOfNamedUseCase() {
            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                declaration("Checkout", List.of(), List.of(), List.of(PLACE)));

            assertThat(List.of(PLACE, PLACE_HANDLER, PLACE_COMMAND)).allSatisfy(type -> {
                assertThat(result.assignments().partitionOf(type)).as(type.simpleName()).contains("Checkout");
                assertThat(result.assignments().byType().get(type).basis()).isEqualTo(Basis.CLASS);
            });
        }

        @Test
        @DisplayName("does not depend on the order of the declarations")
        void shouldNotDependOnOrder() {
            final List<PartitionDeclaration> declarations = new ArrayList<>(shop());
            final PartitionAssignmentService.Result first = service.assign(model(), "shop",
                PartitionKind.BOUNDED_CONTEXT, declarations);
            Collections.reverse(declarations);
            final PartitionAssignmentService.Result second = service.assign(model(), "shop",
                PartitionKind.BOUNDED_CONTEXT, declarations);

            assertThat(second.assignments().byType()).isEqualTo(first.assignments().byType());
        }
    }

    @Nested
    @DisplayName("findings and errors")
    class Findings {

        @Test
        @DisplayName("reports types without part and parts without types")
        void shouldReportMissingAndEmpty() {
            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                declaration("Empty", List.of("nowhere.."), List.of(), List.of()));

            assertThat(result.findings()).filteredOn(finding -> finding.category() == FindingCategory.PARTITION_MISSING)
                .extracting(Finding::type).contains(INVOICE, CLOCK).doesNotContain(STATUS);
            assertThat(result.findings()).filteredOn(finding -> finding.category() == FindingCategory.PARTITION_EMPTY)
                .singleElement().satisfies(finding -> assertThat(finding.arguments()).containsExactly("Empty"));
        }

        @Test
        @DisplayName("derives the part of a type without one from the types it uses (convention partitionDerivation)")
        void shouldDeriveThePartFromTheUsedTypes() {
            final PartitionAssignmentService.Result result = service.assign(model(), "shop",
                PartitionKind.BOUNDED_CONTEXT, List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of())),
                true);

            assertThat(result.assignments().byType().get(INVOICE)).satisfies(assignment -> {
                assertThat(assignment.partition()).isEqualTo("Ordering");
                assertThat(assignment.basis()).isEqualTo(Basis.DERIVED);
                assertThat(assignment.via()).isEqualTo("OrderId");
            });
            assertThat(result.findings()).filteredOn(finding -> finding.category() == FindingCategory.PARTITION_MISSING)
                .extracting(Finding::type).doesNotContain(INVOICE);
        }

        @Test
        @DisplayName("settles a type of several parts by what it returns, then by its name; a tie stays ambiguous")
        void shouldSettleByTheMainSubject() {
            final PartitionAssignmentService.Result result = service.assign(ShopModel.subjects(), "shop",
                PartitionKind.BOUNDED_CONTEXT, List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                    declaration("Billing", List.of(), List.of(INVOICE), List.of())), true);

            assertThat(result.assignments().byType().get(ShopModel.SUMMARY)).satisfies(assignment -> {
                assertThat(assignment.partition()).isEqualTo("Ordering");
                assertThat(assignment.basis()).isEqualTo(Basis.NAME);
                assertThat(assignment.via()).isEqualTo("Order");
            });
            assertThat(result.assignments().byType().get(ShopModel.SUMMARIES)).satisfies(assignment -> {
                assertThat(assignment.partition()).isEqualTo("Ordering");
                assertThat(assignment.basis()).isEqualTo(Basis.RETURN);
                assertThat(assignment.via()).isEqualTo("OrderSummary");
            });
            assertThat(result.assignments().byType().get(ShopModel.SUMMARIES_HANDLER).partition())
                .isEqualTo("Ordering");
            assertThat(result.assignments().byType().get(ShopModel.SUMMARIES_QUERY).partition())
                .isEqualTo("Ordering");
            assertThat(result.assignments().byType().get(ShopModel.REMINDER)).satisfies(assignment -> {
                assertThat(assignment.partition()).isEqualTo("Billing");
                assertThat(assignment.basis()).isEqualTo(Basis.NAME);
            });
            assertThat(result.assignments().byType()).doesNotContainKey(ShopModel.STATISTICS);
            assertThat(result.findings()).filteredOn(finding -> finding.category()
                == FindingCategory.PARTITION_AMBIGUOUS).extracting(Finding::type).contains(ShopModel.STATISTICS);
        }

        @Test
        @DisplayName("leaves a type of several parts ambiguous without the convention partitionDerivation")
        void shouldNotSettleByTheMainSubjectWithoutTheConvention() {
            final PartitionAssignmentService.Result result = service.assign(ShopModel.subjects(), "shop",
                PartitionKind.BOUNDED_CONTEXT, List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of()),
                    declaration("Billing", List.of(), List.of(INVOICE), List.of())), false);

            assertThat(result.assignments().byType()).doesNotContainKeys(ShopModel.SUMMARY, ShopModel.REMINDER);
            assertThat(result.findings()).filteredOn(finding -> finding.category()
                == FindingCategory.PARTITION_AMBIGUOUS).extracting(Finding::type)
                .contains(ShopModel.SUMMARY, ShopModel.REMINDER);
        }

        @Test
        @DisplayName("rejects unknown types, types that are no aggregate root, aggregates named twice and duplicate names")
        void shouldRejectContradictions() {
            final TypeRef unknown = type("domain.Unknown");

            final PartitionAssignmentService.Result result = assign(
                declaration("Ordering", List.of(), List.of(ORDER, unknown, LINE), List.of(unknown)),
                declaration("Ordering", List.of(), List.of(ORDER), List.of()));

            assertThat(result.errors()).anyMatch(error -> error.contains("unknown type " + unknown.qualifiedName()))
                .anyMatch(error -> error.contains(LINE.qualifiedName() + " is no AGGREGATE_ROOT"))
                .anyMatch(error -> error.contains("is already assigned to Ordering"))
                .anyMatch(error -> error.contains("the name is used more than once"))
                .allMatch(error -> error.contains("at line 1, column 3"));
            assertThat(result.assignments().byType()).isEmpty();
        }

        @Test
        @DisplayName("rejects aggregates in an application without aggregates")
        void shouldRejectAggregatesWithoutAggregates() {
            final ArchitectureModel model = model();
            final SortedMap<TypeRef, ResolvedRoles> roles = new TreeMap<>(model.roles());
            roles.remove(ORDER);
            roles.remove(INVOICE);
            final ArchitectureModel withoutRoots = new ArchitectureModel(model.types(), roles, null, null,
                model.scope());

            final PartitionAssignmentService.Result result = service.assign(withoutRoots, "shop", PartitionKind.AREA,
                List.of(declaration("Ordering", List.of(), List.of(ORDER), List.of())));

            assertThat(result.errors()).singleElement().satisfies(error -> assertThat(error)
                .contains("has no aggregates; assign with packages or classes"));
        }
    }
}
