package de.kimmlingen.dddlens.application.analysis.port.out;

import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;

/**
 * An architecture profile: knowledge of one architecture style that rates how well an application follows it and
 * proposes a role for each of its types. A further profile is a further adapter; domain and application stay
 * unchanged.
 */
public interface ArchitectureProfilePort {

    /**
     * Name of the profile, e.g. {@code hexagonal}.
     *
     * @return the name, unique among the profiles
     */
    String name();

    /**
     * Rates how well the application follows the style.
     *
     * @param facts the types of the application
     * @return coverage and characteristics
     */
    ProfileAssessment assess(TypeFacts facts);

    /**
     * Proposes roles, scope and adapter section.
     *
     * @param facts the types of the application
     * @return one candidate per type with a role and the structure
     */
    ProfileProposal propose(TypeFacts facts);
}
