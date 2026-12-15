package de.kimmlingen.dddlens.adapter.out.profiles.application;

import de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder;
import de.kimmlingen.dddlens.adapter.out.profiles.ProfileTestHints;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.adapter.out.profiles.FactsBuilder.ref;
import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("HexagonalApplicationProfileAdapter")
class HexagonalApplicationProfileAdapterTest {

    private final HexagonalApplicationProfileAdapter profile = new HexagonalApplicationProfileAdapter(ProfileTestHints.JAVA);

    @Test
    @DisplayName("proposes primary ports, handlers, commands and secondary ports")
    void shouldProposePortsAndUseCases() {
        final Map<TypeRef, RoleCandidate> candidates = candidates(importer());

        assertThat(roles(candidates, "application.port.in.ImportUseCase"))
            .containsExactly(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT);
        assertThat(roles(candidates, "application.usecase.ImportHandler")).containsExactly(Role.APPLICATION_SERVICE);
        assertThat(roles(candidates, "application.port.in.ImportCommand")).containsExactly(Role.DOMAIN_COMMAND);
        assertThat(roles(candidates, "application.port.out.CatalogPort")).containsExactly(Role.SECONDARY_PORT);
    }

    @Test
    @DisplayName("treats the model package as a whole: application models, identities as values, read models,"
        + " helpers ignored")
    void shouldTreatModelPackageAsWhole() {
        final Map<TypeRef, RoleCandidate> candidates = candidates(importer());

        assertThat(roles(candidates, "application.model.ImportResult")).containsExactly(Role.APPLICATION_MODEL);
        assertThat(roles(candidates, "application.model.ImportStatus")).containsExactly(Role.APPLICATION_MODEL);
        assertThat(roles(candidates, "application.model.CustomerId")).containsExactly(Role.VALUE_OBJECT);
        assertThat(roles(candidates, "application.model.CustomerProjection")).containsExactly(Role.READ_MODEL);
        assertThat(candidates.get(ref("application.model.ImportBuilder")).ignore()).isTrue();
        assertThat(roles(candidates, "domain.Money")).containsExactly(Role.VALUE_OBJECT);
    }

    @Test
    @DisplayName("proposes primary and secondary adapters and ignores the other adapter types")
    void shouldProposeAdapters() {
        final Map<TypeRef, RoleCandidate> candidates = candidates(importer());

        assertThat(roles(candidates, "adapter.in.ImportResource")).containsExactly(Role.PRIMARY_ADAPTER);
        assertThat(roles(candidates, "adapter.out.CatalogClient")).containsExactly(Role.SECONDARY_ADAPTER);
        assertThat(candidates.get(ref("adapter.out.CatalogMapper")).ignore()).isTrue();
    }

    @Test
    @DisplayName("takes a class that inherits a web annotation as primary adapter outside the adapter packages")
    void shouldProposeAdaptersOutsideTheAdapterPackages() {
        final FactsBuilder facts = importer()
            .type("api.ImportsApi", TypeKind.INTERFACE).annotate("api.ImportsApi", "jakarta.ws.rs.Path")
            .type("resources.ImportsResource", TypeKind.CLASS, "api.ImportsApi")
            .field("resources.ImportsResource", "imports", "application.port.in.ImportUseCase")
            .type("resources.ImportsHelper", TypeKind.CLASS);
        final ProfileProposal proposal = profile.propose(facts.build());
        final Map<TypeRef, RoleCandidate> candidates = candidates(facts);

        assertThat(roles(candidates, "resources.ImportsResource")).containsExactly(Role.PRIMARY_ADAPTER);
        assertThat(candidates.get(ref("resources.ImportsResource")).evidence())
            .contains(Evidence.OUTSIDE_ADAPTER_PACKAGE);
        assertThat(candidates).doesNotContainKey(ref("resources.ImportsHelper"));
        assertThat(roles(candidates, "adapter.in.ImportResource")).containsExactly(Role.PRIMARY_ADAPTER);
        assertThat(candidates.get(ref("adapter.in.ImportResource")).evidence())
            .doesNotContain(Evidence.OUTSIDE_ADAPTER_PACKAGE);
        assertThat(proposal.structure().scopePackages()).contains("resources..");
    }

    @Test
    @DisplayName("assesses the profile without the adapters outside the adapter packages")
    void shouldAssessWithoutAdaptersOutsideTheAdapterPackages() {
        final ProfileAssessment without = profile.assess(importer().build());
        final ProfileAssessment with = profile.assess(importer()
            .type("api.ImportsApi", TypeKind.INTERFACE).annotate("api.ImportsApi", "jakarta.ws.rs.Path")
            .type("resources.ImportsResource", TypeKind.CLASS, "api.ImportsApi").build());

        assertThat(with.coverage()).isEqualTo(without.coverage());
        assertThat(with.score()).isEqualTo(without.score());
    }

    @Test
    @DisplayName("leaves classes of the application and classes of other inbound interfaces outside the adapter packages")
    void shouldTakeOnlyHttpClassesOutsideTheLayersAsAdapters() {
        final FactsBuilder facts = importer()
            .type("cli.ImportCommand", TypeKind.CLASS).annotate("cli.ImportCommand", "picocli.CommandLine$Command")
            .type("application.web.ImportsEndpoint", TypeKind.CLASS)
            .annotate("application.web.ImportsEndpoint", "jakarta.ws.rs.Path");
        final Map<TypeRef, RoleCandidate> candidates = candidates(facts);

        assertThat(candidates).doesNotContainKey(ref("cli.ImportCommand"));
        assertThat(candidates.values()).noneMatch(candidate -> candidate.evidence()
            .contains(Evidence.OUTSIDE_ADAPTER_PACKAGE));
    }

    @Test
    @DisplayName("covers application, adapters and the domain package, without inheritance")
    void shouldProposeStructure() {
        final ProfileProposal proposal = profile.propose(importer().build());

        assertThat(proposal.structure().scopePackages()).containsExactly("adapter..", "application..", "domain..");
        assertThat(proposal.structure().inheritRoleToSubtypes()).isFalse();
        assertThat(proposal.structure().adapters().inPackage()).isEqualTo("adapter.in..");
    }

    @Test
    @DisplayName("fits with ports in both directions and adapters, but not with an aggregate")
    void shouldRateByMandatoryCharacteristics() {
        final ProfileAssessment fitting = profile.assess(importer().build());
        final ProfileAssessment withAggregate = profile.assess(importer()
            .type("domain.Order", TypeKind.CLASS).field("domain.Order", "orderId", "domain.OrderId")
            .type("domain.OrderId", TypeKind.RECORD).build());

        assertThat(profile.name()).isEqualTo("hexagonal-application");
        assertThat(fitting.characteristics()).allMatch(ProfileCharacteristic::fulfilled);
        assertThat(fitting.score()).isEqualTo(1.0);
        assertThat(withAggregate.score()).isZero();
    }

    private Map<TypeRef, RoleCandidate> candidates(final FactsBuilder facts) {
        return profile.propose(facts.build()).candidates().stream()
            .collect(Collectors.toMap(RoleCandidate::type, Function.identity()));
    }

    private static List<Role> roles(final Map<TypeRef, RoleCandidate> candidates, final String name) {
        return candidates.get(ref(name)).roles();
    }

    /** A service without domain model that imports data. */
    private static FactsBuilder importer() {
        return new FactsBuilder()
            .type("domain.Money", TypeKind.RECORD)
            .type("application.port.in.ImportUseCase", TypeKind.INTERFACE)
            .method("application.port.in.ImportUseCase", "execute", "application.model.ImportResult", null,
                "application.port.in.ImportCommand")
            .type("application.port.in.ImportCommand", TypeKind.RECORD)
            .type("application.usecase.ImportHandler", TypeKind.CLASS, "application.port.in.ImportUseCase")
            .field("application.usecase.ImportHandler", "catalog", "application.port.out.CatalogPort")
            .type("application.port.out.CatalogPort", TypeKind.INTERFACE)
            .method("application.port.out.CatalogPort", "exists", "boolean", null, "java.lang.String")
            .type("application.model.ImportResult", TypeKind.RECORD)
            .type("application.model.ImportStatus", TypeKind.ENUM)
            .type("application.model.ImportBuilder", TypeKind.CLASS)
            .type("application.model.CustomerId", TypeKind.RECORD)
            .type("application.model.CustomerProjection", TypeKind.RECORD)
            .type("adapter.in.ImportResource", TypeKind.CLASS)
            .field("adapter.in.ImportResource", "imports", "application.port.in.ImportUseCase")
            .type("adapter.out.CatalogClient", TypeKind.CLASS, "application.port.out.CatalogPort")
            .type("adapter.out.CatalogMapper", TypeKind.CLASS);
    }
}
