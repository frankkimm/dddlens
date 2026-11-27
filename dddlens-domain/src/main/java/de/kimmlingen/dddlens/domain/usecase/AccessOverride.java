package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * The access of a port method to its tables as set in the configuration: for all tables the method reaches, with
 * exceptions for single tables.
 *
 * @param entry  the entry as written in the configuration, for messages
 * @param port   the port type
 * @param method name of the method; overloads count together
 * @param access access to all tables of the method; {@code null} if only exceptions are set
 * @param tables exceptions by table name
 */
public record AccessOverride(String entry, TypeRef port, String method, ConfiguredAccess access,
        Map<String, ConfiguredAccess> tables) {

    /**
     * Validates the components and copies the exceptions.
     *
     * @param entry  entry; required
     * @param port   port; required
     * @param method method; required
     * @param access access or {@code null}
     * @param tables exceptions or {@code null}
     */
    public AccessOverride {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(port, "port");
        Objects.requireNonNull(method, "method");
        tables = tables == null ? Map.of() : Map.copyOf(new TreeMap<>(tables));
        if (access == null && tables.isEmpty()) {
            throw new IllegalArgumentException("the access of " + entry + " needs an access or tables");
        }
    }

    /**
     * Returns the access set for a table of the method: its exception, otherwise the access of the method.
     *
     * @param table name of the table
     * @return the setting; {@code null} if neither is set, then the derived access stays
     */
    public ConfiguredAccess accessTo(final String table) {
        final ConfiguredAccess exception = tables.get(table);
        return exception != null ? exception : access;
    }
}
