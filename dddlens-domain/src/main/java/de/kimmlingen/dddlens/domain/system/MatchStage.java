package de.kimmlingen.dddlens.domain.system;

/**
 * How an operation of a specification was found in the code, in the order the stages are tried: the first stage that
 * finds something decides.
 */
public enum MatchStage {

    /** HTTP method and the shape of the path agree, the path of the operation with the path of its server. */
    WITH_SERVER_BASE,

    /** HTTP method and the shape of the path agree once the path of the server is left out of the operation. */
    WITHOUT_SERVER_BASE,

    /** HTTP method and the shape of the path agree once the path prefix of the application is put in front. */
    WITH_PATH_PREFIX,

    /** The method in the code has the identifier of the operation as name. */
    OPERATION_ID;

    /**
     * Name for exports, e.g. {@code withServerBase}.
     *
     * @return the name in camel case
     */
    public String label() {
        return switch (this) {
            case WITH_SERVER_BASE -> "withServerBase";
            case WITHOUT_SERVER_BASE -> "withoutServerBase";
            case WITH_PATH_PREFIX -> "withPathPrefix";
            case OPERATION_ID -> "operationId";
        };
    }
}
