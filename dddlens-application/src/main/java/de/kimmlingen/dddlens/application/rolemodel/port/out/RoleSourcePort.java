package de.kimmlingen.dddlens.application.rolemodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;

/**
 * Source of role assignments (code markers, jMolecules, YAML).
 */
public interface RoleSourcePort {

    /**
     * Returns the kind of source this port reads.
     *
     * @return the kind
     */
    RoleSourceKind kind();

    /**
     * Contributes role assignments.
     *
     * @param context configuration, types and class input
     * @return assignments and findings
     */
    RoleSourceResult contribute(SourceContext context);
}
