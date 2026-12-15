package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import java.util.Objects;

/**
 * An operation of a specification with the endpoint of the code that carries it out.
 *
 * @param operation the operation
 * @param endpoint  the endpoint; {@code null} if none or several were found
 * @param stage     the stage that found the endpoint, or several of them; {@code null} if none was found
 */
public record OperationEndpoint(ApiOperation operation, ApiEndpoint endpoint, MatchStage stage) {

    /**
     * Validates the operation.
     *
     * @param operation not {@code null}
     * @param endpoint  endpoint or {@code null}
     * @param stage     stage or {@code null}
     */
    public OperationEndpoint {
        Objects.requireNonNull(operation, "operation");
    }

    /**
     * Whether the code carries out the operation.
     *
     * @return {@code true} with an endpoint
     */
    public boolean found() {
        return endpoint != null;
    }

    /**
     * Whether several endpoints fit the operation in the same stage, so that none was chosen.
     *
     * @return {@code true} without endpoint but with a stage
     */
    public boolean ambiguous() {
        return endpoint == null && stage != null;
    }
}
