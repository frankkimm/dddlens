package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.DiagramKind;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.ResolvedRoles;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DiagramSelectionService")
class DiagramSelectionServiceTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");
    private static final TypeRef INVOICE = TypeRef.of("com.example.domain.Invoice");
    private static final TypeRef SUMMARY = TypeRef.of("com.example.application.OrderSummary");
    private static final TypeRef SYNC = TypeRef.of("com.example.application.OrderSyncService");
    private static final TypeRef BILLING = TypeRef.of("com.example.application.BillingService");

    @Test
    @DisplayName("skips excluded aggregates and passes flow targets and sources to aggregates and topics")
    void shouldApplyExclusionsAndFlowSources() {
        final var diagrams = new DddlensConfiguration.DiagramsConfig(true, true,
            Map.of("domain.Order", List.of("application.OrderSummary")),
            Map.of("Billing", List.of("domain.Invoice")), false, false, null,
            Map.of("domain.Order", List.of("application.OrderSyncService")),
            Map.of("Billing", List.of("application.BillingService")),
            List.of("domain.Invoice"));
        final var configuration = new DddlensConfiguration(1, "com.example", null, null, null, null, null, null,
            diagrams, null);

        final List<DiagramSpec> specs = new DiagramSelectionService().select(model(), configuration);

        assertThat(specs).extracting(DiagramSpec::kind).containsExactly(DiagramKind.DOMAIN_OVERVIEW,
            DiagramKind.DOMAIN_AGGREGATE, DiagramKind.DOMAIN_TOPIC);
        assertThat(specs.get(1).focus()).containsExactly(ORDER, SUMMARY);
        assertThat(specs.get(1).flowsFrom()).containsExactly(SYNC);
        assertThat(specs.get(2).focus()).containsExactly(INVOICE);
        assertThat(specs.get(2).flowsFrom()).containsExactly(BILLING);
    }

    @Test
    @DisplayName("selects one domain picture under the overview name for a model without aggregates")
    void shouldSelectDomainPictureWithoutAggregates() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(SYNC, TypeInfo.of(SYNC, TypeKind.CLASS));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(SYNC, new ResolvedRoles(new ResolvedRole(new RoleAssignment(SYNC, Role.APPLICATION_SERVICE,
            RoleDetails.none(), RoleSource.of(RoleSourceKind.YAML_RULE, "test")), List.of()), null));
        final var output = new DddlensConfiguration.OutputConfig(null, null, "de", null, DiagramNaming.LEGACY_DE,
            "shop-domain", null, null);
        final var configuration = new DddlensConfiguration(1, "com.example", null, null, null, null, null, null,
            null, output);

        final List<DiagramSpec> specs = new DiagramSelectionService()
            .select(new ArchitectureModel(types, roles, null, null, null), configuration);

        assertThat(specs).extracting(DiagramSpec::kind).containsExactly(DiagramKind.DOMAIN_MODEL);
        assertThat(specs.get(0).id()).isEqualTo("shop-domain");
        assertThat(specs.get(0).title()).isEqualTo("Domänenmodell");
        assertThat(DiagramNaming.of(output).folder(DiagramKind.DOMAIN_MODEL)).isEqualTo("domaene");
    }

    private static ArchitectureModel model() {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        List.of(ORDER, INVOICE, SUMMARY, SYNC, BILLING).forEach(type -> types.put(type,
            TypeInfo.of(type, TypeKind.CLASS)));
        final var roles = new TreeMap<TypeRef, ResolvedRoles>();
        roles.put(ORDER, aggregate(ORDER));
        roles.put(INVOICE, aggregate(INVOICE));
        return new ArchitectureModel(types, roles, null, null, null);
    }

    private static ResolvedRoles aggregate(final TypeRef type) {
        return new ResolvedRoles(new ResolvedRole(new RoleAssignment(type, Role.AGGREGATE_ROOT, RoleDetails.none(),
            RoleSource.of(RoleSourceKind.YAML_CLASS, "test")), List.of()), null);
    }
}
