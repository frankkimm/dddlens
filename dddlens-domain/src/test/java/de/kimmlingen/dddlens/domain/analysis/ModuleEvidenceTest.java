package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleDependency;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import de.kimmlingen.dddlens.domain.module.ModuleInfo;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ModuleEvidence")
class ModuleEvidenceTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.Order");

    private static final TypeRef CONTROLLER = TypeRef.of("com.example.OrderController");

    private static final TypeRef REPOSITORY = TypeRef.of("com.example.JpaOrders");

    private static final TypeRef PORT = TypeRef.of("com.example.Orders");

    private static final ModuleFacts FACTS = new ModuleFacts(List.of(
        module("shop-domain", List.of()),
        module("shop-application", List.of()),
        module("shop-web", List.of(library("org.springframework", "spring-web", LibraryGroup.WEB))),
        module("shop-store", List.of(library("jakarta.persistence", "jakarta.persistence-api",
            LibraryGroup.PERSISTENCE)))),
        List.of(dependency("shop-application", "shop-domain"), dependency("shop-web", "shop-application"),
            dependency("shop-store", "shop-application")), null, null);

    private static final Map<TypeRef, String> MODULES = Map.of(ORDER, "shop-domain", CONTROLLER, "shop-web",
        REPOSITORY, "shop-store", PORT, "shop-application");

    private final ModuleEvidence evidence = new ModuleEvidence();

    @Test
    @DisplayName("adds name and libraries as signs and raises the confidence")
    void shouldAddTheSignsOfTheModule() {
        final List<RoleCandidate> result = evidence.apply(List.of(
            RoleCandidate.of(ORDER, List.of(Role.AGGREGATE_ROOT), null, List.of(Evidence.of(EvidenceKind.PACKAGE,
                "(base package)"))),
            RoleCandidate.of(CONTROLLER, List.of(Role.PRIMARY_ADAPTER), null, List.of(Evidence.of(
                EvidenceKind.NAME_SUFFIX, "Controller")))), MODULES, FACTS);

        assertThat(result.get(0).evidence()).extracting(Evidence::kind).contains(EvidenceKind.MODULE_NAME,
            EvidenceKind.MODULE_LIBRARY);
        assertThat(result.get(0).confidence()).isEqualTo(Confidence.HIGH);
        assertThat(result.get(1).evidence()).contains(new Evidence(EvidenceKind.MODULE_LIBRARY,
            "org.springframework:spring-web", null));
        assertThat(result.get(1).confidence()).isEqualTo(Confidence.HIGH);
    }

    @Test
    @DisplayName("lowers the confidence when the module contradicts the role")
    void shouldLowerTheConfidenceOnAContradiction() {
        final RoleCandidate candidate = RoleCandidate.of(REPOSITORY, List.of(Role.PRIMARY_ADAPTER), null, List.of(
            Evidence.of(EvidenceKind.ANNOTATION, "RestController"), Evidence.of(EvidenceKind.NAME_SUFFIX, "x")));

        final RoleCandidate result = evidence.apply(List.of(candidate), MODULES, FACTS).getFirst();

        assertThat(result.evidence()).anyMatch(sign -> sign.kind() == EvidenceKind.MODULE_LIBRARY
            && "suggests OUTBOUND_ADAPTER".equals(sign.detail()));
        assertThat(result.confidence()).isEqualTo(Confidence.MEDIUM);
    }

    @Test
    @DisplayName("tells the layers the modules suggest, and nothing without modules")
    void shouldTellTheHints() {
        assertThat(evidence.hints(MODULES, FACTS)).isEqualTo(Map.of(ORDER, ModuleLayer.DOMAIN, CONTROLLER,
            ModuleLayer.INBOUND_ADAPTER, REPOSITORY, ModuleLayer.OUTBOUND_ADAPTER, PORT, ModuleLayer.APPLICATION));
        assertThat(evidence.hints(MODULES, ModuleFacts.NONE)).isEmpty();
        final List<RoleCandidate> unchanged = List.of(RoleCandidate.of(PORT, List.of(), null, List.of(Evidence.of(
            EvidenceKind.PACKAGE, "x"))));
        assertThat(evidence.apply(unchanged, MODULES, ModuleFacts.NONE)).isSameAs(unchanged);
        assertThat(evidence.apply(unchanged, MODULES, FACTS)).isEqualTo(unchanged);
    }

    private static ModuleInfo module(final String name, final List<ExternalDependency> external) {
        return new ModuleInfo(name, "com.example:" + name, true, external, null, false, null);
    }

    private static ExternalDependency library(final String groupId, final String artifactId,
            final LibraryGroup group) {
        return new ExternalDependency(groupId, artifactId, "compile", group);
    }

    private static ModuleDependency dependency(final String from, final String to) {
        return new ModuleDependency(from, to, "compile", null);
    }
}
