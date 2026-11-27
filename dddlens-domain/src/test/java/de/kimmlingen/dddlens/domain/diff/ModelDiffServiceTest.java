package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.export.ExportFixtures;
import de.kimmlingen.dddlens.domain.export.ExportedApplication;
import de.kimmlingen.dddlens.domain.export.ExportedEdges;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Inbound;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Interface;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.Outbound;
import de.kimmlingen.dddlens.domain.export.ExportedEdges.PersistenceType;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedOperation;
import de.kimmlingen.dddlens.domain.export.ExportedRelation;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.export.ExportFixtures.BASE;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.finding;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.model;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.relation;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.role;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ModelDiffService")
class ModelDiffServiceTest {

    private static final String ENTITY = "DDD:ENTITY";
    private static final String ROOT = "DDD:AGGREGATE_ROOT";
    private static final String VALUE = "DDD:VALUE_OBJECT";

    private final ModelDiffService service = new ModelDiffService();

    private static String name(final String relative) {
        return BASE + "." + relative;
    }

    @Nested
    @DisplayName("types")
    class Types {

        @Test
        @DisplayName("names an added, a removed and a type with changed role, with old and new value")
        void shouldNameAddedRemovedAndChangedRole() {
            final ModelDiff diff = service.compare(
                model("from", type("domain.Order", ENTITY), type("domain.Draft", ENTITY)),
                model("to", type("domain.Order", ROOT), type("domain.Voucher", VALUE)));

            assertThat(diff.types()).extracting(TypeChange::type)
                .containsExactly(name("domain.Draft"), name("domain.Order"), name("domain.Voucher"));
            assertThat(diff.types(ChangeKind.REMOVED)).singleElement()
                .satisfies(change -> assertThat(change.before().roles()).containsExactly("ENTITY"));
            assertThat(diff.types(ChangeKind.ADDED)).singleElement()
                .satisfies(change -> assertThat(change.after().describe()).isEqualTo("VALUE_OBJECT"));
            assertThat(diff.types(ChangeKind.ROLE_CHANGED)).singleElement().satisfies(change -> {
                assertThat(change.kinds()).containsExactly(ChangeKind.ROLE_CHANGED);
                assertThat(change.before().describe()).isEqualTo("ENTITY");
                assertThat(change.after().describe()).isEqualTo("AGGREGATE_ROOT");
            });
        }

        @Test
        @DisplayName("names changed details of the same role")
        void shouldNameChangedDetails() {
            final ModelDiff diff = service.compare(model("from", withDetails("orderId")),
                model("to", withDetails("number")));

            assertThat(diff.types()).singleElement().satisfies(change -> {
                assertThat(change.kinds()).containsExactly(ChangeKind.DETAILS_CHANGED);
                assertThat(change.after().describe()).isEqualTo("AGGREGATE_ROOT (identityField: number)");
            });
        }

        @Test
        @DisplayName("names another source of the same role as changed assignment, not as changed role")
        void shouldNameChangedSourceAsAssignment() {
            final ExportedType byRule = type("domain.Order", ROOT);
            final ExportedType single = new ExportedType(byRule.name(), "CLASS",
                List.of(role(ROOT, "YAML_CLASS", "classes[0]", Map.of())), "Domain", "d", "shop");

            final ModelDiff diff = service.compare(model("from", byRule), model("to", single));

            assertThat(diff.types()).singleElement().satisfies(change -> {
                assertThat(change.kinds()).containsExactly(ChangeKind.ASSIGNMENT_CHANGED);
                assertThat(change.before().sources()).containsExactly("YAML_RULE rule");
                assertThat(change.after().sources()).containsExactly("YAML_CLASS classes[0]");
            });
            assertThat(diff.summary().rolesChanged()).isZero();
        }

        @Test
        @DisplayName("names another layer or module")
        void shouldNameChangedPlacement() {
            final ExportedType moved = new ExportedType(name("domain.Order"), "CLASS",
                List.of(role(ROOT, "YAML_RULE", "rule", Map.of())), "Domain", "d", "shop-core");

            final ModelDiff diff = service.compare(model("from", type("domain.Order", ROOT)), model("to", moved));

            assertThat(diff.types()).singleElement().satisfies(change -> {
                assertThat(change.kinds()).containsExactly(ChangeKind.PLACEMENT_CHANGED);
                assertThat(change.before().describePlacement()).isEqualTo("Domain, shop");
                assertThat(change.after().describePlacement()).isEqualTo("Domain, shop-core");
            });
        }

        @Test
        @DisplayName("ignores the placement if one export does not record it")
        void shouldIgnorePlacementOfOldExport() {
            final ExportedType withoutPlacement = new ExportedType(name("domain.Order"), "CLASS",
                List.of(role(ROOT, "YAML_RULE", "rule", Map.of())), null, null, null);
            final ExportedModel old = model("from", null, List.of(withoutPlacement), List.of(), List.of(), null);

            final ModelDiff diff = service.compare(old, model("to", type("domain.Order", ROOT)));

            assertThat(diff.types()).isEmpty();
            assertThat(diff.placementState()).isEqualTo(new GroupState(false, List.of(GroupState.FROM)));
        }

        private ExportedType withDetails(final String identityField) {
            return new ExportedType(name("domain.Order"), "CLASS",
                List.of(role(ROOT, "YAML_RULE", "rule", Map.of("identityField", identityField))), "Domain", "d",
                "shop");
        }
    }

    @Nested
    @DisplayName("moved types")
    class Moved {

        @Test
        @DisplayName("name an unambiguous pair with the same simple name and roles as moved")
        void shouldNameUnambiguousPairAsMoved() {
            final ModelDiff diff = service.compare(model("from", type("domain.Price", VALUE)),
                model("to", type("domain.pricing.Price", VALUE)));

            assertThat(diff.types()).singleElement().satisfies(change -> {
                assertThat(change.kinds()).containsExactly(ChangeKind.MOVED);
                assertThat(change.type()).isEqualTo(name("domain.pricing.Price"));
                assertThat(change.previousName()).isEqualTo(name("domain.Price"));
            });
        }

        @Test
        @DisplayName("count as removed and added if two candidates have the same simple name")
        void shouldNotPairAmbiguousCandidates() {
            final ModelDiff diff = service.compare(
                model("from", type("domain.Price", VALUE), type("legacy.Price", VALUE)),
                model("to", type("domain.pricing.Price", VALUE)));

            assertThat(diff.types()).extracting(change -> change.kinds().first())
                .containsExactly(ChangeKind.REMOVED, ChangeKind.ADDED, ChangeKind.REMOVED);
        }

        @Test
        @DisplayName("count as removed and added if the role differs")
        void shouldNotPairDifferentRoles() {
            final ModelDiff diff = service.compare(model("from", type("domain.Price", VALUE)),
                model("to", type("domain.pricing.Price", ENTITY)));

            assertThat(diff.types()).extracting(change -> change.kinds().first())
                .containsExactly(ChangeKind.REMOVED, ChangeKind.ADDED);
            assertThat(diff.summary().typesMoved()).isZero();
        }

        @Test
        @DisplayName("keep their relations and findings, which are compared under the new name")
        void shouldRenameRelationsOfMovedType() {
            final ExportedModel from = model("from", "0.1.0", List.of(type("domain.Order", ROOT),
                type("domain.Price", VALUE)), List.of(relation("domain.Order", "domain.Price", "price")),
                List.of(finding("X", "DDDLENS-200", "WARNING", "domain.Price", "x")), null);
            final ExportedModel to = model("to", "0.1.0", List.of(type("domain.Order", ROOT),
                type("domain.pricing.Price", VALUE)), List.of(relation("domain.Order", "domain.pricing.Price",
                    "price")), List.of(finding("X", "DDDLENS-200", "WARNING", "domain.pricing.Price", "x")), null);

            final ModelDiff diff = service.compare(from, to);

            assertThat(diff.types()).extracting(TypeChange::kinds).containsExactly(
                new TreeSet<>(List.of(ChangeKind.MOVED)));
            assertThat(diff.relations()).isEmpty();
            assertThat(diff.findings()).isEmpty();
        }
    }

    @Nested
    @DisplayName("relations")
    class Relations {

        @Test
        @DisplayName("name added and removed relations with kind and label")
        void shouldNameAddedAndRemovedRelations() {
            final ExportedModel from = model("from", "0.1.0", List.of(), List.of(relation("domain.Order",
                "domain.Line", "lines")), List.of(), null);
            final ExportedModel to = model("to", "0.1.0", List.of(), List.of(relation("domain.Order",
                "domain.Voucher", "voucher")), List.of(), null);

            final ModelDiff diff = service.compare(from, to);

            assertThat(diff.relations()).extracting(RelationChange::added, change -> change.relation().label())
                .containsExactly(tuple(false, "lines"),
                    tuple(true, "voucher"));
            assertThat(diff.summary().relationsAdded()).isOne();
            assertThat(diff.summary().relationsRemoved()).isOne();
        }
    }

    @Nested
    @DisplayName("edges")
    class Edges {

        @Test
        @DisplayName("name added and removed ports, adapters, interfaces, operations, persistence types and tables")
        void shouldNameEveryCategory() {
            final ExportedEdges before = new ExportedEdges(
                List.of(new Inbound(name("adapter.in.OrderController"),
                    List.of(new Interface(name("api.OrdersApi"), List.of(new ExportedOperation("get", "GET",
                        "/orders/{id}")))), List.of())),
                List.of(new Outbound(name("adapter.out.PaymentAdapter"), List.of(name("PaymentPort")),
                    List.of(new Interface(name("PaymentClient"), List.of())), List.of())),
                List.of(new PersistenceType(name("OrderEntity"), "ORDERS")),
                List.of(new ExportedEdges.ForeignKey(null, "LINE", "ORDER_ID", "ORDERS", "ID")), List.of());
            final ExportedEdges after = new ExportedEdges(
                List.of(new Inbound(name("adapter.in.ShopController"),
                    List.of(new Interface(name("api.ShopApi"), List.of(new ExportedOperation("place", "POST",
                        "/orders")))), List.of())),
                List.of(new Outbound(name("adapter.out.MailAdapter"), List.of(),
                    List.of(new Interface(name("MailClient"), List.of(new ExportedOperation("send", null, null)))),
                    List.of())),
                List.of(new PersistenceType(name("CustomerEntity"), "CUSTOMERS")), List.of(), List.of());
            final ExportedModel from = model("from", "0.1.0", List.of(type("app.PlaceOrderUseCase",
                "HEXAGONAL:PRIMARY_PORT")), List.of(), List.of(), before);
            final ExportedModel to = model("to", "0.1.0", List.of(type("app.VoucherPort",
                "HEXAGONAL:SECONDARY_PORT")), List.of(), List.of(), after);

            final ModelDiff diff = service.compare(from, to);

            assertThat(diff.edgesState()).isEqualTo(GroupState.COMPARED);
            assertThat(diff.edges()).filteredOn(EdgeChange::added).extracting(EdgeChange::category)
                .containsExactlyInAnyOrder(
                    EdgeCategory.OUTBOUND_PORT, EdgeCategory.INBOUND_ADAPTER, EdgeCategory.OUTBOUND_ADAPTER,
                    EdgeCategory.OFFERED_INTERFACE, EdgeCategory.USED_INTERFACE, EdgeCategory.OPERATION,
                    EdgeCategory.OPERATION, EdgeCategory.PERSISTENCE_TYPE, EdgeCategory.TABLE);
            assertThat(diff.edges()).filteredOn(change -> !change.added()).extracting(EdgeChange::category)
                .contains(EdgeCategory.INBOUND_PORT, EdgeCategory.FOREIGN_KEY, EdgeCategory.TABLE);
            assertThat(diff.edges()).filteredOn(change -> change.category() == EdgeCategory.OPERATION)
                .extracting(EdgeChange::subject, EdgeChange::owner)
                .containsExactly(tuple("send", name("MailClient")),
                    tuple("get (GET /orders/{id})", name("api.OrdersApi")),
                    tuple("place (POST /orders)", name("api.ShopApi")));
            assertThat(diff.summary().edgesAdded()).isEqualTo(9);
        }

        @Test
        @DisplayName("name an operation with changed HTTP details as removed and added")
        void shouldNameChangedHttpDetails() {
            final ModelDiff diff = service.compare(withOperation("GET", "/orders/{id}"),
                withOperation("GET", "/orders/{orderId}/details"));

            assertThat(diff.edges()).extracting(EdgeChange::added, EdgeChange::subject).containsExactly(
                tuple(false, "get (GET /orders/{id})"),
                tuple(true, "get (GET /orders/{orderId}/details)"));
        }

        @Test
        @DisplayName("are not comparable if an export of an earlier version has no edges, and still compare ports")
        void shouldMarkMissingSectionAsNotComparable() {
            final ExportedModel old = model("from", null, List.of(type("app.OrderPort", "HEXAGONAL:SECONDARY_PORT")),
                List.of(), List.of(), null);

            final ModelDiff diff = service.compare(old, withOperation("GET", "/x"));

            assertThat(diff.edgesState().comparable()).isFalse();
            assertThat(diff.edgesState().missingIn()).containsExactly(GroupState.FROM);
            assertThat(diff.edges()).extracting(EdgeChange::category).containsExactly(EdgeCategory.OUTBOUND_PORT);
            assertThat(GroupState.of(false, false).missingIn()).containsExactly(GroupState.FROM, GroupState.TO);
            assertThat(GroupState.of(true, false).missingIn()).containsExactly(GroupState.TO);
        }

        private ExportedModel withOperation(final String method, final String path) {
            return model("state", "0.1.0", List.of(), List.of(), List.of(), new ExportedEdges(
                List.of(new Inbound(name("adapter.in.OrderController"),
                    List.of(new Interface(name("api.OrdersApi"), List.of(new ExportedOperation("get", method, path)))),
                    List.of())), List.of(), List.of(), List.of(), List.of()));
        }
    }

    @Nested
    @DisplayName("findings")
    class Findings {

        @Test
        @DisplayName("name new and resolved findings and count new unassigned types and errors")
        void shouldNameNewAndResolvedFindings() {
            final ExportedModel from = model("from", "0.1.0", List.of(), List.of(),
                List.of(finding("CONFLICT", "DDDLENS-101", "WARNING", "domain.A", "old")), null);
            final ExportedModel to = model("to", "0.1.0", List.of(), List.of(),
                List.of(finding(ExportedFinding.UNASSIGNED, "DDDLENS-103", "WARNING", "domain.Clock", "no role"),
                    finding("BROKEN", "DDDLENS-104", ExportedFinding.ERROR, "domain.B", "error")), null);

            final ModelDiff diff = service.compare(from, to);

            assertThat(diff.findings()).extracting(FindingChange::added, change -> change.finding().code())
                .containsExactly(tuple(false, "DDDLENS-101"),
                    tuple(true, "DDDLENS-103"),
                    tuple(true, "DDDLENS-104"));
            final DiffSummary summary = diff.summary();
            assertThat(summary.findingsNew()).isEqualTo(2);
            assertThat(summary.findingsResolved()).isOne();
            assertThat(summary.newUnassigned()).isOne();
            assertThat(summary.newErrors()).isOne();
        }

        @Test
        @DisplayName("ignore the language of the messages")
        void shouldIgnoreLanguage() {
            final ExportedModel english = model("from", "0.1.0", List.of(), List.of(),
                List.of(finding(ExportedFinding.UNASSIGNED, "DDDLENS-103", "WARNING", "domain.Clock", "no role")),
                null);
            final ExportedModel german = new ExportedModel("to", 1, "0.2.0", "de", english.application(), List.of(),
                List.of(), List.of(finding(ExportedFinding.UNASSIGNED, "DDDLENS-103", "WARNING", "domain.Clock",
                    "hat keine Rolle")), null);

            assertThat(service.compare(english, german).empty()).isTrue();
        }
    }

    @Nested
    @DisplayName("whole comparison")
    class Whole {

        @Test
        @DisplayName("is empty for identical exports and names the states")
        void shouldBeEmptyForIdenticalExports() {
            final ExportedModel model = model("main", type("domain.Order", ROOT), type("domain.Line", ENTITY));

            final ModelDiff diff = service.compare(model, model);

            assertThat(diff.empty()).isTrue();
            assertThat(diff.summary().total()).isZero();
            assertThat(diff.sameApplication()).isTrue();
            assertThat(diff.from()).isEqualTo(new StateInfo("main", "0.1.0", "1.0.0", null));
        }

        @Test
        @DisplayName("does not depend on the order of the types in the exports")
        void shouldNotDependOnOrder() {
            final List<ExportedType> types = new ArrayList<>(List.of(type("domain.A", ROOT), type("domain.B", ENTITY),
                type("domain.C", VALUE)));
            final ExportedModel from = model("from", type("domain.A", ENTITY));
            final ExportedModel sorted = model("to", "0.1.0", types, List.of(), List.of(), null);
            Collections.reverse(types);
            final ExportedModel reversed = model("to", "0.1.0", types, List.of(), List.of(), null);

            assertThat(service.compare(from, sorted)).isEqualTo(service.compare(from, reversed));
        }

        @Test
        @DisplayName("notices exports of different applications")
        void shouldNoticeDifferentApplications() {
            final ExportedModel other = new ExportedModel("to", 1, "0.1.0", "en",
                new ExportedApplication("org.other", null, null, null, "a1b2c3d", true), List.of(), List.of(),
                List.of(), null);

            final ModelDiff diff = service.compare(model("from"), other);

            assertThat(diff.sameApplication()).isFalse();
            assertThat(diff.to().revision()).isEqualTo("a1b2c3d");
        }

        @Test
        @DisplayName("counts every kind of change in the summary")
        void shouldCountEveryKind() {
            final ModelDiff diff = service.compare(
                model("from", type("domain.Order", ENTITY), type("domain.Draft", ENTITY), type("domain.Price", VALUE)),
                model("to", type("domain.Order", ROOT), type("domain.Voucher", ENTITY),
                    type("domain.pricing.Price", VALUE)));

            final DiffSummary summary = diff.summary();
            assertThat(List.of(summary.typesAdded(), summary.typesRemoved(), summary.typesMoved(),
                summary.rolesChanged())).containsExactly(1, 1, 1, 1);
            assertThat(summary.total()).isEqualTo(4);
            assertThat(diff.types(ChangeKind.MOVED)).extracting(TypeChange::previousName)
                .containsExactly(name("domain.Price"));
            assertThat(diff.relations()).isEmpty();
            assertThat(new ExportedRelation("a", "b", null, " ", null).label()).isNull();
        }
    }
}
