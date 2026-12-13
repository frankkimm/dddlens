package de.kimmlingen.dddlens.domain.deployment;

/**
 * The groups in which the resources of a namespace are shown, one row each in this order, so that every kind stands
 * at the same place in every application and environment.
 */
public enum ResourceGroup {

    /** Workloads, their scaling and their storage. */
    WORKLOAD,

    /** Services and access from outside. */
    ACCESS,

    /** Configurations and secrets. */
    CONFIGURATION,

    /** Rules of network and mesh. */
    NETWORK,

    /** Monitors and rules of observation. */
    OBSERVATION,

    /** Everything else. */
    OTHER;

    /**
     * Name of the group in outputs, e.g. {@code network}.
     *
     * @return the name
     */
    public String label() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
