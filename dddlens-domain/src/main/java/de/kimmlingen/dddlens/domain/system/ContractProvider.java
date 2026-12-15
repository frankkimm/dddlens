package de.kimmlingen.dddlens.domain.system;

import java.util.List;
import java.util.Objects;

/**
 * An application that offers the operations of a specification.
 *
 * @param application the application
 * @param declared    whether the workspace or the catalogue names it as provider; otherwise its endpoints cover the
 *                    most operations of all applications, at least half of them
 * @param analysed    whether its code was analysed, so that its endpoints are known
 * @param operations  each operation of the specification with the endpoint of the application that carries it out
 */
public record ContractProvider(String application, boolean declared, boolean analysed,
        List<OperationEndpoint> operations) {

    /**
     * Validates and copies.
     *
     * @param application not {@code null}
     * @param declared    whether declared
     * @param analysed    whether analysed
     * @param operations  {@code null} becomes empty
     */
    public ContractProvider {
        Objects.requireNonNull(application, "application");
        operations = operations == null ? List.of() : List.copyOf(operations);
    }

    /**
     * The number of operations the application carries out.
     *
     * @return the number of operations with an endpoint
     */
    public long covered() {
        return operations.stream().filter(OperationEndpoint::found).count();
    }
}
