package de.kimmlingen.dddlens.domain.system;

/**
 * How the code deviates from a contract.
 */
public enum DeviationKind {

    /** The provider carries out an operation of the specification nowhere in its code. */
    OPERATION_WITHOUT_ENDPOINT,

    /** The provider has an endpoint no specification it provides describes. */
    ENDPOINT_WITHOUT_CONTRACT,

    /** Nobody uses the contract. */
    UNUSED,

    /** An application names the contract as used, but none of its clients calls an operation of it. */
    CONSUMED_WITHOUT_CLIENT;

    /**
     * Name for exports, e.g. {@code operationWithoutEndpoint}.
     *
     * @return the name in camel case
     */
    public String label() {
        final String[] parts = name().toLowerCase(java.util.Locale.ROOT).split("_");
        final StringBuilder result = new StringBuilder(parts[0]);
        for (int i = 1; i < parts.length; i++) {
            result.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        }
        return result.toString();
    }
}
