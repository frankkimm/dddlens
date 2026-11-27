package de.kimmlingen.dddlens.domain.diff;

import de.kimmlingen.dddlens.domain.diff.SystemDiff.InterfaceRelationChange;
import de.kimmlingen.dddlens.domain.diff.SystemDiff.ParticipantChange;
import de.kimmlingen.dddlens.domain.export.ExportedFinding;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.InterfaceLink;
import de.kimmlingen.dddlens.domain.export.ExportedSystem.Participant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static de.kimmlingen.dddlens.domain.export.ExportFixtures.finding;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.model;
import static de.kimmlingen.dddlens.domain.export.ExportFixtures.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@DisplayName("DiffCondition")
class DiffConditionTest {

    private final ModelDiffService service = new ModelDiffService();

    @ParameterizedTest(name = "{0}")
    @EnumSource(DiffCondition.class)
    @DisplayName("is not met without any change")
    void shouldNotBeMetWithoutChange(final DiffCondition condition) {
        final ExportedModel model = model("a", type("domain.Order", "DDD:ENTITY"));
        final SystemDiff system = new SystemDiff("a", "b", null, null, null);

        assertThat(condition.count(List.of(service.compare(model, model)), system)).isZero();
        assertThat(DiffCondition.parse(condition.text())).isEqualTo(condition);
    }

    @Test
    @DisplayName("counts the changes that meet each condition")
    void shouldCountChangesPerCondition() {
        final ExportedModel from = model("from", "0.1.0",
            List.of(type("domain.Order", "DDD:ENTITY"), type("domain.Draft", "DDD:ENTITY")), List.of(), List.of(),
            null);
        final ExportedModel to = model("to", "0.1.0", List.of(type("domain.Order", "DDD:AGGREGATE_ROOT")), List.of(),
            List.of(finding(ExportedFinding.UNASSIGNED, "DDDLENS-103", "WARNING", "domain.Clock", "x"),
                finding("BROKEN", "DDDLENS-104", ExportedFinding.ERROR, "domain.B", "y")), null);
        final List<ModelDiff> diffs = List.of(service.compare(from, to));

        assertThat(DiffCondition.NEW_UNASSIGNED.count(diffs, null)).isOne();
        assertThat(DiffCondition.NEW_FINDINGS.count(diffs, null)).isEqualTo(2);
        assertThat(DiffCondition.NEW_ERRORS.count(diffs, null)).isOne();
        assertThat(DiffCondition.ROLE_CHANGED.count(diffs, null)).isOne();
        assertThat(DiffCondition.REMOVED_TYPE.count(diffs, null)).isOne();
        assertThat(DiffCondition.ANY.count(diffs, null)).isEqualTo(4);
        assertThat(DiffCondition.NEW_SYSTEM_RELATION.count(diffs, null)).isZero();
    }

    @Test
    @DisplayName("counts new connections between systems only with a compared system overview")
    void shouldCountSystemRelationsOnlyWithSystemDiff() {
        final InterfaceLink link = new InterfaceLink("shop", "payment", "PaymentApi", "PaymentClient", "derived");
        final SystemDiff system = new SystemDiff("a", "b",
            List.of(new ParticipantChange("payment", null, new Participant("payment", "application", "analysed"))),
            List.of(new InterfaceRelationChange(true, link), new InterfaceRelationChange(false, link)), null);

        assertThat(DiffCondition.NEW_SYSTEM_RELATION.count(List.of(), system)).isOne();
        assertThat(DiffCondition.NEW_SYSTEM_RELATION.count(List.of(), null)).isZero();
        assertThat(DiffCondition.ANY.count(List.of(), system)).isEqualTo(3);
    }

    @Test
    @DisplayName("parses names regardless of case and blanks and names the allowed ones for an unknown name")
    void shouldParseNames() {
        assertThat(DiffCondition.parse(" New-Unassigned ")).isEqualTo(DiffCondition.NEW_UNASSIGNED);
        assertThatIllegalArgumentException().isThrownBy(() -> DiffCondition.parse("nonsense"))
            .withMessageContaining("nonsense")
            .withMessageContaining("new-unassigned, new-findings, new-errors, role-changed, removed-type, "
                + "new-system-relation, any");
        assertThatIllegalArgumentException().isThrownBy(() -> DiffCondition.parse(null));
    }
}
