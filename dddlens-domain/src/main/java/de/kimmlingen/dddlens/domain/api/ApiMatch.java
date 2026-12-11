package de.kimmlingen.dddlens.domain.api;

import de.kimmlingen.dddlens.domain.frontend.ApiCall;
import java.util.List;

/**
 * The calls of a frontend matched to operations and the operations to endpoints, with the findings.
 *
 * @param calls      per call the backend, operation and endpoint it reaches, as far as known
 * @param operations per operation of the specifications of the backends the frontend uses its endpoint and callers
 * @param findings   where frontend, specification and backend do not fit together
 */
public record ApiMatch(List<CallTarget> calls, List<OperationTarget> operations, List<ApiFinding> findings) {

    /**
     * Copies the lists.
     *
     * @param calls      {@code null} becomes empty
     * @param operations {@code null} becomes empty
     * @param findings   {@code null} becomes empty
     */
    public ApiMatch {
        calls = calls == null ? List.of() : List.copyOf(calls);
        operations = operations == null ? List.of() : List.copyOf(operations);
        findings = findings == null ? List.of() : List.copyOf(findings);
    }

    /**
     * Where a call goes.
     *
     * @param call        the call
     * @param application the backend; {@code null} if unknown
     * @param operation   the operation; {@code null} if none fits
     * @param endpoint    the endpoint of the backend; {@code null} if none fits
     */
    public record CallTarget(ApiCall call, String application, ApiOperation operation, ApiEndpoint endpoint) {
    }

    /**
     * An operation with its endpoint and the calls of it.
     *
     * @param application the backend whose specification has it
     * @param operation   the operation
     * @param endpoint    its endpoint; {@code null} if the backend has none
     * @param callers     the calls of it
     */
    public record OperationTarget(String application, ApiOperation operation, ApiEndpoint endpoint,
            List<ApiCall> callers) {

        /**
         * Copies the callers.
         *
         * @param application any
         * @param operation   not {@code null}
         * @param endpoint    any
         * @param callers     {@code null} becomes empty
         */
        public OperationTarget {
            callers = callers == null ? List.of() : List.copyOf(callers);
        }
    }
}
