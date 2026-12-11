package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;

/**
 * Contributes roles of types, e.g. from the annotations of a library of DDD markers.
 */
public interface RoleSourceExtension extends DddlensExtension, RoleSourcePort {
}
