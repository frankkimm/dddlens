package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_ADAPTER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_CLIENT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.BANK_PORT;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.TRANSFER;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.application;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.client;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.model;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.op;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.outbound;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.port;
import static de.kimmlingen.dddlens.domain.system.SystemFixtures.workspace;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Values and rules of the system overview")
class SystemValuesTest {

    @Test
    @DisplayName("relationship kinds and external system kinds have names for the workspace file")
    void shouldNameKinds() {
        assertThat(RelationKind.ANTICORRUPTION_LAYER.fileName()).isEqualTo("anticorruption-layer");
        assertThat(RelationKind.ofFileName(" Open-Host-Service ")).contains(RelationKind.OPEN_HOST_SERVICE);
        assertThat(RelationKind.ofFileName("acl")).isEmpty();
        assertThat(RelationKind.ofFileName(null)).isEmpty();
        assertThat(RelationKind.fileNames()).startsWith("partnership, shared-kernel");
        assertThat(RelationKind.CUSTOMER_SUPPLIER.label()).isEqualTo("Customer/Supplier");
        assertThat(ExternalSystem.Kind.ofFileName("Frontend")).contains(ExternalSystem.Kind.FRONTEND);
        assertThat(ExternalSystem.Kind.ofFileName("other")).isEmpty();
        assertThat(ExternalSystem.Kind.ofFileName(null)).isEmpty();
    }

    @Test
    @DisplayName("validates its values")
    void shouldValidateValues() {
        assertThatThrownBy(() -> new ExternalSystem(" ", ExternalSystem.Kind.PARTNER, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ExternalSystem(" bank ", ExternalSystem.Kind.PARTNER, " ").description()).isNull();
        assertThatThrownBy(() -> new DeclaredRelation("a", " ", null, null, null, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(new DeclaredRelation("a", "b", " ", " ", null, " ", null))
            .extracting(DeclaredRelation::client, DeclaredRelation::interfaceName, DeclaredRelation::prefix)
            .containsOnlyNulls();
        assertThatThrownBy(() -> new SourceLocation(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SystemSettings(Path.of("relative"), false, null, false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ContextRelation("a", "b", null, ContextRelation.Origin.SUGGESTED, null, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ApplicationInput("a", null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ApplicationInput.notAnalysed("a", "failed").offered()).isEmpty();
        assertThat(ApplicationInput.notAnalysed("a", "failed").clients()).isEmpty();
    }

    @Test
    @DisplayName("keeps errors and turns warnings into errors only in strict mode")
    void shouldApplyStrictMode() {
        final SystemFinding warning = SystemFinding.of(SystemFinding.Category.UNMATCHED_CLIENT, "a", "C", "m");
        final SystemFinding info = SystemFinding.of(SystemFinding.Category.SELF_CALL, "a", "C", "m");

        assertThat(warning.inMode(false)).isSameAs(warning);
        assertThat(warning.inMode(true).severity()).isEqualTo(Severity.ERROR);
        assertThat(info.inMode(true)).isSameAs(info);
        assertThat(SystemFinding.Category.UNMATCHED_CLIENT.label()).isEqualTo("unmatched-client");
    }

    @Test
    @DisplayName("suggests Conformist when a model of the partner appears in a port, also as type argument")
    void shouldSuggestConformist() {
        final UsedInterface bank = new UsedInterface("payment", BANK_CLIENT, BANK_ADAPTER,
            List.of(op("transfer", "POST", "/transfers", "")), List.of(TRANSFER));
        final MethodInfo list = new MethodInfo("all", List.of(), TypeRef.of("java.util.List"), List.of(),
            "List<Transfer>");

        assertThat(new ConformistRule().suggest(bank, model(List.of(), List.of(),
            List.of(outbound(BANK_ADAPTER, BANK_PORT, client(BANK_CLIENT, TRANSFER))), port(BANK_PORT, list))))
            .get().satisfies(suggestion -> {
                assertThat(suggestion.kind()).isEqualTo(RelationKind.CONFORMIST);
                assertThat(suggestion.evidence()).containsExactly("BankPort.all uses Transfer");
            });
        assertThat(new AnticorruptionLayerRule().suggest(bank, model(List.of(), List.of(),
            List.of(outbound(BANK_ADAPTER, BANK_PORT, client(BANK_CLIENT, TRANSFER))), port(BANK_PORT, list))))
            .isEmpty();
    }

    @Test
    @DisplayName("suggests nothing without the adapter or the ports in the model")
    void shouldNotSuggestWithoutSigns() {
        final UsedInterface bank = new UsedInterface("payment", BANK_CLIENT, BANK_ADAPTER, List.of(),
            List.of(TRANSFER));

        assertThat(new ConformistRule().suggest(bank, model(List.of(), List.of(), List.of()))).isEmpty();
        assertThat(new AnticorruptionLayerRule().suggest(bank, model(List.of(), List.of(), List.of()))).isEmpty();
        assertThat(new AnticorruptionLayerRule().suggest(bank, model(List.of(), List.of(),
            List.of(outbound(BANK_ADAPTER, BANK_PORT, client(BANK_CLIENT, TRANSFER)))))).isEmpty();
    }

    @Test
    @DisplayName("validates external systems and declared relationships of the workspace")
    void shouldValidateWorkspaceDeclarations() {
        final ExternalSystem bank = new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null);
        final ExternalSystem twin = new ExternalSystem("order", ExternalSystem.Kind.FRONTEND, null);
        final Workspace workspace = workspace(List.of(bank, twin), List.of(
            new DeclaredRelation("order", "nowhere", null, null, null, null, new SourceLocation(4, 3)),
            new DeclaredRelation("bank", "bank", "Client", null, null, null, null),
            new DeclaredRelation("order", "bank", "C", "Api", RelationKind.CONFORMIST, null, null),
            new DeclaredRelation("order", "bank", "D", null, RelationKind.PARTNERSHIP, null, null)),
            application("order"));

        assertThat(workspace.validate()).extracting(Object::toString).containsExactly(
            "external system order: the name is used more than once",
            "relation from order to nowhere at line 4, column 3: unknown participant nowhere",
            "relation from order to nowhere at line 4, column 3: name the client of order",
            "relation from bank to bank: a participant cannot relate to itself",
            "relation from bank to bank: client is only allowed from an application",
            "relation from order to bank: interface is only allowed to an application",
            "relation from order to bank: kind partnership contradicts kind conformist of another relation between "
                + "the same pair");
        assertThat(workspace.select(java.util.Set.of("order")).relations()).hasSize(4);
        assertThat(workspace.application("none")).isNull();
        assertThat(workspace.external("bank")).isEqualTo(bank);
        assertThat(Workspace.complete(java.util.Set.of())).isTrue();
        assertThat(Workspace.complete(java.util.Set.of("order"))).isFalse();
    }

    @Test
    @DisplayName("rejects an application output directory that is the output directory of the system")
    void shouldRejectSystemOutputCollision() {
        final Workspace workspace = new Workspace(SystemFixtures.ROOT.resolve("dddlens-workspace.yaml"),
            List.of(application("system")));

        assertThat(workspace.validate()).extracting(Object::toString).containsExactly("system: output directory "
            + SystemFixtures.ROOT.resolve("system") + " is also the output directory of the system overview");
    }
}
