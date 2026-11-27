package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Values of the analysis")
class AnalysisValuesTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef ORDER_ID = TypeRef.of("com.example.domain.OrderId");
    private static final TypeRef REPOSITORY = TypeRef.of("com.example.application.port.out.OrderRepository");
    private static final Evidence PACKAGE = Evidence.of(EvidenceKind.PACKAGE, "domain..");

    @Test
    @DisplayName("a sign needs a value and describes itself")
    void shouldValidateEvidence() {
        assertThatThrownBy(() -> Evidence.of(EvidenceKind.PACKAGE, " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(Evidence.of(EvidenceKind.NAME_SUFFIX, "Id").describe()).isEqualTo("NAME_SUFFIX Id");
        assertThat(new Evidence(EvidenceKind.SIGNATURE, "loads and saves", "Order").describe())
            .isEqualTo("SIGNATURE loads and saves (Order)");
        assertThat(EvidenceKind.SUPERTYPE.strong()).isTrue();
        assertThat(EvidenceKind.PACKAGE.strong()).isFalse();
    }

    @Test
    @DisplayName("a candidate has at most one role per family, at least one sign, and sorts both")
    void shouldValidateCandidate() {
        final RoleCandidate candidate = RoleCandidate.of(ORDER, List.of(Role.PRIMARY_PORT, Role.APPLICATION_SERVICE),
            null, List.of(PACKAGE, Evidence.of(EvidenceKind.ANNOTATION, "Entity"), PACKAGE));

        assertThat(candidate.roles()).containsExactly(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT);
        assertThat(candidate.evidence()).hasSize(2).first().extracting(Evidence::kind)
            .isEqualTo(EvidenceKind.ANNOTATION);
        assertThat(candidate.confidence()).isEqualTo(Confidence.HIGH);
        assertThat(candidate.ignore()).isFalse();
        assertThat(candidate.needsSingleAssignment()).isFalse();
        assertThat(candidate.reaches(Confidence.HIGH)).isTrue();
        assertThatThrownBy(() -> RoleCandidate.of(ORDER, List.of(Role.ENTITY, Role.AGGREGATE_ROOT), null,
            List.of(PACKAGE))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RoleCandidate.of(ORDER, List.of(Role.ENTITY), null, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(RoleCandidate.of(ORDER, null, null, List.of(PACKAGE)).ignore()).isTrue();
        assertThat(RoleCandidate.of(ORDER, List.of(Role.AGGREGATE_ROOT),
            RoleDetails.none().withIdentityField("id"), List.of(PACKAGE)).needsSingleAssignment()).isTrue();
    }

    @Test
    @DisplayName("a rule matches at least two types, has an id and a pattern, and describes its pattern")
    void shouldValidateRule() {
        final RuleProposal rule = new RuleProposal("use-cases", "application.port.in..", TypeKind.INTERFACE,
            "UseCase", null, List.of(Role.APPLICATION_SERVICE), false, 0, new TreeSet<>(Set.of(ORDER, ORDER_ID)),
            null, Confidence.MEDIUM, null);

        assertThat(rule.pattern()).isEqualTo("application.port.in.. interface *UseCase");
        assertThat(rule.section()).isEqualTo(RuleSection.INBOUND_PORTS);
        assertThat(rule.withId("x").withPriority(20).withComment("c")).satisfies(copy -> {
            assertThat(copy.id()).isEqualTo("x");
            assertThat(copy.priority()).isEqualTo(20);
            assertThat(copy.comment()).isEqualTo("c");
        });
        assertThatThrownBy(() -> new RuleProposal("a", "domain..", null, null, null, null, false, 0,
            new TreeSet<>(Set.of(ORDER)), null, Confidence.LOW, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuleProposal(" ", "domain..", null, null, null, null, false, 0,
            new TreeSet<>(Set.of(ORDER, ORDER_ID)), null, Confidence.LOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuleProposal("a", "domain..", null, " ", null, null, false, 0,
            new TreeSet<>(Set.of(ORDER, ORDER_ID)), null, Confidence.LOW, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RuleProposal("a", "domain..", null, null, null, null, false, -1,
            new TreeSet<>(Set.of(ORDER, ORDER_ID)), null, Confidence.LOW, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the section follows from the roles")
    void shouldDetermineSection() {
        assertThat(RuleSection.of(List.of(Role.IDENTITY), TypeKind.RECORD)).isEqualTo(RuleSection.DOMAIN);
        assertThat(RuleSection.of(List.of(Role.DOMAIN_COMMAND), TypeKind.RECORD))
            .isEqualTo(RuleSection.INBOUND_PORTS);
        assertThat(RuleSection.of(List.of(Role.APPLICATION_SERVICE), TypeKind.CLASS))
            .isEqualTo(RuleSection.APPLICATION);
        assertThat(RuleSection.of(List.of(Role.REPOSITORY), TypeKind.INTERFACE))
            .isEqualTo(RuleSection.OUTBOUND_PORTS);
        assertThat(RuleSection.of(List.of(Role.SECONDARY_ADAPTER), TypeKind.CLASS)).isEqualTo(RuleSection.ADAPTERS);
        assertThat(RuleSection.of(List.of(), TypeKind.CLASS)).isEqualTo(RuleSection.IGNORED);
    }

    @Test
    @DisplayName("single assignments, ignored packages and the structure validate and sort their content")
    void shouldValidateProposals() {
        final ClassProposal single = ClassProposal.of(RoleCandidate.of(ORDER, List.of(Role.AGGREGATE_ROOT), null,
            List.of(PACKAGE)), TypeKind.CLASS).withComment("checked");
        assertThat(single.comment()).isEqualTo("checked");
        assertThat(single.ignore()).isFalse();
        assertThat(single.section()).isEqualTo(RuleSection.DOMAIN);

        assertThatThrownBy(() -> new IgnoreProposal("..mapper..", 0, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new IgnoreProposal("..mapper..", 3, null).confidence()).isEqualTo(Confidence.LOW);

        final StructureProposal structure = new StructureProposal(null, List.of(new IgnoreProposal("b..", 3, "r"),
            new IgnoreProposal("a..", 4, "r")), true, new AdapterStructure(null, null, null, null, null));
        assertThat(structure.ignorePackages()).extracting(IgnoreProposal::pattern).containsExactly("a..", "b..");
        assertThat(structure.adapters()).isNull();
        assertThat(structure.withAdapters(new AdapterStructure(null, "adapter.in..", null, null, null)).adapters())
            .isNotNull();
        assertThat(structure.withIgnorePackages(List.of()).ignorePackages()).isEmpty();
        assertThat(new AdapterStructure(null, null, null, null, null).withLiquibaseChangelogs("db/changelog")
            .isEmpty()).isFalse();
        assertThatThrownBy(() -> new ProfileCharacteristic(" ", true, true, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("a profile proposal has at most one candidate per type, sorted by type")
    void shouldValidateProfileProposal() {
        final RoleCandidate order = RoleCandidate.of(ORDER, List.of(Role.AGGREGATE_ROOT), null, List.of(PACKAGE));
        final RoleCandidate id = RoleCandidate.of(ORDER_ID, List.of(Role.IDENTITY), null, List.of(PACKAGE));
        final StructureProposal structure = new StructureProposal(List.of("domain.."), null, false, null);

        assertThat(new ProfileProposal(List.of(id, order), structure).candidates()).containsExactly(order, id);
        assertThatThrownBy(() -> new ProfileProposal(List.of(order, order), structure))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the facts know base package, relative packages, dependencies and supertypes")
    void shouldDescribeFacts() {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS).withFields(List.of(new FieldInfo("id", ORDER_ID,
            Cardinality.ONE), new FieldInfo("note", TypeRef.of("java.lang.String"), Cardinality.ONE))));
        types.put(ORDER_ID, TypeInfo.of(ORDER_ID, TypeKind.RECORD));
        types.put(REPOSITORY, new TypeInfo(REPOSITORY, TypeKind.INTERFACE, null, null, null, List.of(
            new MethodInfo("save", List.of(ORDER), TypeRef.of("void"), null)), null, null));
        final TypeFacts facts = TypeFacts.of("com.example", types, List.of(ORDER));

        assertThat(facts.uses(ORDER)).containsExactly(ORDER_ID);
        assertThat(facts.uses(REPOSITORY)).containsExactly(ORDER);
        assertThat(facts.usedBy(ORDER)).containsExactly(REPOSITORY);
        assertThat(facts.uses(TypeRef.of("x.Y"))).isEmpty();
        assertThat(facts.relativePackage(REPOSITORY)).isEqualTo("application.port.out");
        assertThat(facts.relativePackage(TypeRef.of("com.example.Root"))).isEmpty();
        assertThat(facts.relativePackage(TypeRef.of("org.other.Type"))).isEqualTo("org.other");
        assertThat(facts.inBase(TypeRef.of("com.examples.Type"))).isFalse();
        assertThat(facts.codeRoles()).containsExactly(ORDER);
        assertThat(facts.info(ORDER).kind()).isEqualTo(TypeKind.CLASS);
        assertThatThrownBy(() -> TypeFacts.of(" ", types, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("the base package is the longest package holding at least 90 % of the types")
    void shouldFindBasePackage() {
        final List<TypeRef> types = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            types.add(TypeRef.of("com.example.shop.domain.T" + i));
        }
        types.add(TypeRef.of("com.example.shop.application.A"));
        types.add(TypeRef.of("com.example.shop.application.B"));
        assertThat(TypeFacts.basePackageOf(types)).contains("com.example.shop");
        types.add(TypeRef.of("com.example.shop.domain.T8"));
        types.add(TypeRef.of("com.example.shop.domain.T9"));
        types.add(TypeRef.of("com.example.shop.domain.T10"));
        types.add(TypeRef.of("com.example.shop.domain.T11"));
        types.add(TypeRef.of("com.example.shop.domain.T12"));
        types.add(TypeRef.of("com.example.shop.domain.T13"));
        types.add(TypeRef.of("com.example.shop.domain.T14"));
        types.add(TypeRef.of("com.example.shop.domain.T15"));
        types.add(TypeRef.of("com.example.shop.domain.T16"));
        types.add(TypeRef.of("com.example.shop.domain.T17"));
        assertThat(TypeFacts.basePackageOf(types)).contains("com.example.shop.domain");
        types.subList(10, types.size()).clear();

        types.add(TypeRef.of("org.other.B"));
        types.add(TypeRef.of("org.other.C"));
        assertThat(TypeFacts.basePackageOf(types)).isEmpty();
        assertThat(TypeFacts.basePackageOf(List.of(TypeRef.of("Plain")))).isEmpty();
    }

    @Test
    @DisplayName("the configuration proposal sorts its lists and requires unique rule ids")
    void shouldValidateConfigurationProposal() {
        final RuleProposal values = new RuleProposal("values", "domain..", null, null, null,
            List.of(Role.VALUE_OBJECT), false, 0, new TreeSet<>(Set.of(ORDER, ORDER_ID)), null, Confidence.LOW, null);
        final RuleProposal ports = new RuleProposal("outbound-ports", "application.port.out..", null, null, null,
            List.of(Role.SECONDARY_PORT), false, 0, new TreeSet<>(Set.of(ORDER, ORDER_ID)), null, Confidence.LOW,
            null);
        final StructureProposal structure = new StructureProposal(List.of("domain.."), null, false, null);
        final ConfigurationProposal proposal = new ConfigurationProposal("com.example", "hexagonal", false,
            List.of(new ProfileAssessment("layered", 0.2, null), new ProfileAssessment("hexagonal", 0.9, null)),
            structure, List.of(ports, values), null, null, 0, 0, null, AnalysisStatus.COMPLETE);

        assertThat(proposal.rules()).containsExactly(values, ports);
        assertThat(proposal.assessments().getFirst().profile()).isEqualTo("hexagonal");
        assertThat(proposal.selectedAssessment()).isPresent();
        assertThat(proposal.withSelfCheck(new TreeSet<>(Set.of(ORDER)), List.of(), 5, 1)).satisfies(checked -> {
            assertThat(checked.open()).containsExactly(ORDER);
            assertThat(checked.scopeTypeCount()).isEqualTo(5);
            assertThat(checked.codeRoleCount()).isEqualTo(1);
        });
        assertThatThrownBy(() -> new ConfigurationProposal("com.example", "hexagonal", false, null, structure,
            List.of(values, values), null, null, 0, 0, null, AnalysisStatus.COMPLETE))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConfigurationProposal("com.example", "hexagonal", false, null, structure,
            null, null, null, -1, 0, null, AnalysisStatus.COMPLETE)).isInstanceOf(IllegalArgumentException.class);
    }
}
