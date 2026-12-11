package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.adapter.out.profiles.PackageSegments.Area;
import de.kimmlingen.dddlens.adapter.out.profiles.hexagonal.HexagonalProfileAdapter;
import de.kimmlingen.dddlens.adapter.out.profiles.layered.LayeredProfileAdapter;
import de.kimmlingen.dddlens.domain.analysis.Confidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder.BASE;
import static de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder.ref;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Projects cut by business context and own DDD markers")
class ContextAndMarkersTest {

    @Test
    @DisplayName("takes the first segment naming a layer at any depth, but not below generated interfaces or clients")
    void shouldRecogniseLayersBelowBusinessContexts() {
        assertThat(PackageSegments.area("lending.patron.model")).isEqualTo(Area.DOMAIN);
        assertThat(PackageSegments.area("ordering.application.port.in")).isEqualTo(Area.APPLICATION);
        assertThat(PackageSegments.area("ordering.infrastructure.jpa")).isEqualTo(Area.ADAPTER);
        assertThat(PackageSegments.area("api.command.rest.model")).isEqualTo(Area.OTHER);
        assertThat(PackageSegments.area("client.payment.model")).isEqualTo(Area.OTHER);
        assertThat(PackageSegments.has("ordering.application.port.in", PackageSegments.INBOUND)).isTrue();
        assertThat(PackageSegments.has("in.application.port", PackageSegments.INBOUND)).isFalse();
        assertThat(PackageSegments.root("lending.patron.model.events")).isEqualTo("lending.patron.model..");
        assertThat(PackageSegments.root("catalogue.web")).isEqualTo("catalogue..");
    }

    @Test
    @DisplayName("recognises own markers and those of jMolecules by name, not other annotations of the same name")
    void shouldRecogniseOwnMarkers() {
        final TypeFacts facts = new FactsBuilder()
            .type("shared.ValueObject", TypeKind.INTERFACE)
            .type("shared.AggregateRoot", TypeKind.ANNOTATION)
            .type("cargo.Delivery", TypeKind.CLASS, "shared.ValueObject")
            .type("cargo.Cargo", TypeKind.CLASS).annotate("cargo.Cargo", BASE + ".shared.AggregateRoot")
            .type("cargo.Leg", TypeKind.CLASS).annotate("cargo.Leg", "jakarta.persistence.Entity")
            .type("cargo.Voyage", TypeKind.CLASS).annotate("cargo.Voyage", "org.jmolecules.ddd.annotation.Entity")
            .build();

        assertThat(OwnMarkers.of(facts, ProfileTestHints.JAVA, ref("cargo.Delivery"))).hasValueSatisfying(marker -> {
            assertThat(marker.role()).isEqualTo(Role.VALUE_OBJECT);
            assertThat(marker.evidence().kind()).isEqualTo(EvidenceKind.SUPERTYPE);
        });
        assertThat(OwnMarkers.of(facts, ProfileTestHints.JAVA, ref("cargo.Cargo"))).hasValueSatisfying(marker ->
            assertThat(marker.role()).isEqualTo(Role.AGGREGATE_ROOT));
        assertThat(OwnMarkers.of(facts, ProfileTestHints.JAVA, ref("cargo.Voyage"))).hasValueSatisfying(marker ->
            assertThat(marker.role()).isEqualTo(Role.ENTITY));
        assertThat(OwnMarkers.of(facts, ProfileTestHints.JAVA, ref("cargo.Leg"))).isEmpty();
        assertThat(OwnMarkers.of(facts, ProfileTestHints.JAVA, ref("cargo.Unknown"))).isEmpty();
        assertThat(OwnMarkers.isMarker(facts, ProfileTestHints.JAVA, ref("shared.ValueObject"))).isTrue();
        assertThat(OwnMarkers.isMarker(facts, ProfileTestHints.JAVA, ref("cargo.Delivery"))).isFalse();
    }

    @Test
    @DisplayName("proposes aggregates, values and identities of a domain below business contexts with own markers")
    void shouldProposeMarkedDomainBelowBusinessContexts() {
        final TypeFacts facts = new FactsBuilder()
            .type("shared.DomainEntity", TypeKind.INTERFACE)
            .type("shared.ValueObject", TypeKind.INTERFACE)
            .type("ordering.model.Order", TypeKind.CLASS, "shared.DomainEntity")
            .field("ordering.model.Order", "total", "ordering.model.Amount")
            .type("ordering.model.Line", TypeKind.CLASS, "shared.DomainEntity")
            .type("ordering.model.Amount", TypeKind.CLASS, "shared.ValueObject")
            .field("ordering.model.Amount", "cents", "java.lang.Long")
            .type("ordering.model.CustomerId", TypeKind.CLASS).field("ordering.model.CustomerId", "value",
                "java.util.UUID")
            .type("ordering.model.Orders", TypeKind.INTERFACE)
            .method("ordering.model.Orders", "save", "void", null, "ordering.model.Order")
            .method("ordering.model.Orders", "find", "ordering.model.Order", null, "java.lang.String")
            .build();

        final Map<String, List<Role>> roles = roles(new HexagonalProfileAdapter(ProfileTestHints.JAVA).propose(facts).candidates());

        assertThat(roles).containsEntry("Order", List.of(Role.AGGREGATE_ROOT))
            .containsEntry("Line", List.of(Role.ENTITY))
            .containsEntry("Amount", List.of(Role.VALUE_OBJECT))
            .containsEntry("CustomerId", List.of(Role.IDENTITY))
            .containsEntry("Orders", List.of(Role.REPOSITORY))
            .doesNotContainKey("DomainEntity");
        assertThat(new HexagonalProfileAdapter(ProfileTestHints.JAVA).propose(facts).structure().scopePackages()).containsExactly(
            "ordering.model..");
    }

    @Test
    @DisplayName("takes a package named after a business concept as domain when its types have roles from the code")
    void shouldTakeBusinessPackagesWithCodeRolesAsDomain() {
        final TypeFacts facts = new FactsBuilder()
            .type("order.Order", TypeKind.CLASS).codeRole("order.Order")
            .type("order.OrderLine", TypeKind.RECORD)
            .build();

        assertThat(new HexagonalCandidates(facts, ProfileTestHints.JAVA).domain()).containsExactly(ref("order.Order"));
    }

    @Test
    @DisplayName("layered: finds the identity in a superclass, ignores exceptions and keeps controllers out of the scope")
    void shouldCompleteLayeredProfile() {
        final TypeFacts facts = new FactsBuilder()
            .type("model.BaseEntity", TypeKind.ABSTRACT_CLASS)
            .annotatedField("model.BaseEntity", "id", "java.lang.Integer", "jakarta.persistence.Id")
            .type("owner.Owner", TypeKind.CLASS, "model.BaseEntity").annotate("owner.Owner", "jakarta.persistence.Entity")
            .type("owner.OwnerRepository", TypeKind.INTERFACE)
            .method("owner.OwnerRepository", "save", "void", null, "owner.Owner")
            .type("owner.OwnerNotFound", TypeKind.CLASS, "java.lang.Throwable")
            .type("web.OwnerController", TypeKind.CLASS).annotate("web.OwnerController",
                "org.springframework.stereotype.Controller")
            .type("web.OwnerForm", TypeKind.CLASS)
            .build();

        final var proposal = new LayeredProfileAdapter(ProfileTestHints.JAVA).propose(facts);
        final Map<String, RoleCandidate> candidates = proposal.candidates().stream()
            .collect(Collectors.toMap(candidate -> candidate.type().simpleName(), candidate -> candidate));

        assertThat(candidates.get("Owner").roles()).containsExactly(Role.AGGREGATE_ROOT);
        assertThat(candidates.get("Owner").details().identityField()).isEqualTo("id");
        assertThat(candidates.get("OwnerNotFound").roles()).isEmpty();
        assertThat(proposal.structure().scopePackages()).contains("owner..").doesNotContain("web..");
    }

    @Test
    @DisplayName("layered: takes the embedded key of a common superclass as identity, not as value object")
    void shouldTakeInheritedEmbeddedKeyAsIdentity() {
        final TypeFacts facts = new FactsBuilder()
            .type("shared.AggregateId", TypeKind.CLASS).annotate("shared.AggregateId", "jakarta.persistence.Embeddable")
            .field("shared.AggregateId", "value", "java.lang.String")
            .type("shared.BaseAggregateRoot", TypeKind.ABSTRACT_CLASS)
            .annotatedField("shared.BaseAggregateRoot", "aggregateId", "shared.AggregateId",
                "jakarta.persistence.EmbeddedId")
            .type("crm.Customer", TypeKind.CLASS, "shared.BaseAggregateRoot")
            .annotate("crm.Customer", "jakarta.persistence.Entity")
            .build();

        final Map<String, RoleCandidate> candidates = new LayeredProfileAdapter(ProfileTestHints.JAVA).propose(facts).candidates()
            .stream().collect(Collectors.toMap(candidate -> candidate.type().simpleName(), candidate -> candidate));

        assertThat(candidates.get("AggregateId").roles()).containsExactly(Role.IDENTITY);
        assertThat(candidates.get("Customer").details().identityField()).isEqualTo("aggregateId");
    }

    @Test
    @DisplayName("layered: recognises an application service by its interface and gives the interface the role too")
    void shouldRecogniseServiceImplementations() {
        final TypeFacts facts = new FactsBuilder()
            .type("domain.Cargo", TypeKind.CLASS).annotate("domain.Cargo", "jakarta.persistence.Entity")
            .type("domain.CargoRepository", TypeKind.INTERFACE)
            .method("domain.CargoRepository", "store", "void", null, "domain.Cargo")
            .type("application.BookingService", TypeKind.INTERFACE)
            .method("application.BookingService", "bookNewCargo", "java.lang.String", null, "java.lang.String")
            .type("application.impl.BookingServiceImpl", TypeKind.CLASS, "application.BookingService")
            .field("application.impl.BookingServiceImpl", "cargoRepository", "domain.CargoRepository")
            .build();

        final Map<String, List<Role>> roles = roles(new LayeredProfileAdapter(ProfileTestHints.JAVA).propose(facts).candidates());

        assertThat(roles).containsEntry("BookingServiceImpl", List.of(Role.APPLICATION_SERVICE))
            .containsEntry("BookingService", List.of(Role.APPLICATION_SERVICE));
    }

    @Test
    @DisplayName("layered: a factory creating entities is a domain service, an embedded value has a second sign")
    void shouldRecogniseFactoriesAndEmbeddedValues() {
        final TypeFacts facts = new FactsBuilder()
            .type("cargo.Cargo", TypeKind.CLASS).annotate("cargo.Cargo", "jakarta.persistence.Entity")
            .field("cargo.Cargo", "itinerary", "cargo.Itinerary")
            .type("cargo.Itinerary", TypeKind.CLASS).annotate("cargo.Itinerary", "jakarta.persistence.Embeddable")
            .type("cargo.CargoFactory", TypeKind.CLASS)
            .method("cargo.CargoFactory", "createCargo", "cargo.Cargo", null, "java.lang.String")
            .type("cargo.LabelFactory", TypeKind.CLASS)
            .method("cargo.LabelFactory", "label", "java.lang.String", null, "cargo.Cargo")
            .build();

        final Map<String, RoleCandidate> candidates = new LayeredProfileAdapter(ProfileTestHints.JAVA).propose(facts).candidates()
            .stream().collect(Collectors.toMap(candidate -> candidate.type().simpleName(), candidate -> candidate));

        assertThat(candidates.get("CargoFactory").roles()).containsExactly(Role.DOMAIN_SERVICE);
        assertThat(candidates.get("CargoFactory").confidence()).isEqualTo(Confidence.HIGH);
        assertThat(candidates.get("Itinerary").roles()).containsExactly(Role.VALUE_OBJECT);
        assertThat(candidates.get("Itinerary").confidence()).isEqualTo(Confidence.HIGH);
        assertThat(candidates).as("a factory of no entity stays without role").doesNotContainKey("LabelFactory");
    }

    private static Map<String, List<Role>> roles(final List<RoleCandidate> candidates) {
        return candidates.stream().collect(Collectors.toMap(candidate -> candidate.type().simpleName(),
            RoleCandidate::roles));
    }
}
