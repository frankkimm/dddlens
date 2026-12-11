package de.kimmlingen.dddlens.domain.convention;

import java.util.Arrays;
import java.util.Optional;

/**
 * A convention of dddlens: what holds without an entry in the configuration. Each can be switched off in the
 * section {@code conventions} of the configuration.
 */
public enum Convention {

    /** The rules of the architecture profile hold without being written down. */
    PROFILE_RULES("profileRules"),

    /** Usual technical packages (mapper, error, security, logging, util, utils, config and those of technologies) are
     *  left out of the analysis. */
    TECHNICAL_PACKAGES("technicalPackages"),

    /** Nested types take the role or the ignoring of the type around them. */
    NESTED_TYPES("nestedTypes"),

    /** Parts are recognised by a package per part, before or after the layer. */
    PARTITION_PACKAGES("partitionPackages"),

    /** Types without part belong to the part whose domain types they use. */
    PARTITION_DERIVATION("partitionDerivation"),

    /** Projections and read models belong to the aggregate they are read from. */
    AGGREGATE_FLOWS("aggregateFlows"),

    /** Ports read and write the aggregates of the tables their adapters use; read models are projected from the
     *  aggregates their fields name. */
    DATA_ACCESS("dataAccess"),

    /** Outbound adapters the file does not group are grouped by the aggregate they persist or their ports serve. */
    ADAPTER_GROUPS("adapterGroups"),

    /** Defaults of the diagrams follow from the application, e.g. sequences when it has use cases. */
    DIAGRAM_DEFAULTS("diagramDefaults"),

    /** A table one use case writes and another reads hands work over between them, e.g. an outbox. */
    HANDOVERS("handovers");

    private final String id;

    Convention(final String id) {
        this.id = id;
    }

    /**
     * Returns the identifier, as the configuration names it.
     *
     * @return e.g. {@code technicalPackages}
     */
    public String id() {
        return id;
    }

    /**
     * Finds a convention by its identifier.
     *
     * @param id identifier, e.g. {@code nestedTypes}
     * @return the convention; empty for an unknown identifier
     */
    public static Optional<Convention> ofId(final String id) {
        return Arrays.stream(values()).filter(convention -> convention.id.equals(id)).findFirst();
    }
}
