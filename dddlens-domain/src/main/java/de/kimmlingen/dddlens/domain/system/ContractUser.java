package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiOperation;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A participant that uses a contract: an application with a client or a step of a process, or a frontend.
 *
 * @param participant the application or frontend
 * @param via         how it uses the contract
 * @param declared    whether the workspace names it as user ({@code consumesApis})
 * @param operations  the operations it uses, each once in the order of the specification; empty for a declaration
 *                    without client
 */
public record ContractUser(String participant, UseVia via, boolean declared, List<ApiOperation> operations)
        implements Comparable<ContractUser> {

    private static final Comparator<ContractUser> ORDER = Comparator.comparing(ContractUser::participant)
        .thenComparing(user -> user.via().type()).thenComparing(user -> user.via().shown());

    /**
     * Validates and copies.
     *
     * @param participant not {@code null}
     * @param via         not {@code null}
     * @param declared    whether declared
     * @param operations  {@code null} becomes empty; duplicates are dropped
     */
    public ContractUser {
        Objects.requireNonNull(participant, "participant");
        Objects.requireNonNull(via, "via");
        operations = operations == null ? List.of() : operations.stream().distinct().toList();
    }

    /**
     * Returns this user as declared in the workspace.
     *
     * @return the user with {@code declared} set
     */
    public ContractUser asDeclared() {
        return new ContractUser(participant, via, true, operations);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ContractUser other) {
        return ORDER.compare(this, other);
    }
}
