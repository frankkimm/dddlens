package de.kimmlingen.dddlens.acceptance;

import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;

/**
 * An architecture profile that exists only in this test: every class is an application service, every record a
 * value. It shows that a further profile is a further adapter, without a change to domain or application.
 */
class TestOnlyProfile implements ArchitectureProfilePort {

    /** Name of the profile. */
    static final String NAME = "test-only";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public ProfileAssessment assess(final TypeFacts facts) {
        return new ProfileAssessment(NAME, 0.5, List.of());
    }

    @Override
    public ProfileProposal propose(final TypeFacts facts) {
        final List<RoleCandidate> candidates = facts.types().values().stream()
            .filter(info -> facts.inBase(info.type()))
            .filter(info -> info.kind() == TypeKind.CLASS || info.kind() == TypeKind.RECORD)
            .map(info -> RoleCandidate.of(info.type(), List.of(info.kind() == TypeKind.RECORD ? Role.VALUE_OBJECT
                : Role.APPLICATION_SERVICE), null, List.of(Evidence.of(EvidenceKind.PACKAGE, "(test)"),
                    Evidence.of(EvidenceKind.TYPE_KIND, info.kind().name()))))
            .toList();
        final String root = facts.relativePackage(candidates.getFirst().type());
        return new ProfileProposal(candidates, new StructureProposal(List.of(root.isEmpty() ? ".." : root + ".."),
            null, false, null));
    }
}
