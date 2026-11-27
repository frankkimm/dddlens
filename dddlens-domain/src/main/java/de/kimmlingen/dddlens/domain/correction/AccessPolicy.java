package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.usecase.AccessOverride;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Decides what setting the access of a port method to a table writes into the configuration: the access of the whole
 * method if the method reaches only this table, otherwise an exception for the table. An existing exception for the
 * table is changed, never doubled. Removing the setting takes away the exception of the table, otherwise the access of
 * the method, so the access is derived from the names again.
 */
public final class AccessPolicy {

    private static final List<String> VALUES = List.of("read", "write", "none");

    /**
     * Decides a setting.
     *
     * @param access {@code read}, {@code write}, {@code none}; {@code null} to remove the setting
     * @param facts  what is known about the method and the table
     * @return the change of the configuration or why it is not allowed
     */
    public CorrectionPolicy.Decision decide(final String access, final Facts facts) {
        Objects.requireNonNull(facts, "facts");
        if (access != null && !VALUES.contains(access)) {
            return rejected(Rejection.Code.INVALID_ACCESS, "access");
        }
        if (!facts.reached()) {
            return rejected(Rejection.Code.ACCESS_NOT_REACHED, "method");
        }
        final AccessOverride existing = facts.existing();
        final String method = existing == null ? facts.method() : existing.entry();
        final boolean exception = existing != null && existing.tables().containsKey(facts.table());
        if (access == null) {
            if (exception) {
                return accepted(new ConfigurationChange.SetAccess(method, facts.table(), null));
            }
            if (existing != null && existing.access() != null) {
                return accepted(new ConfigurationChange.SetAccess(method, null, null));
            }
            return rejected(Rejection.Code.NO_ENTRY, "access");
        }
        final boolean onlyThisTable = facts.tables().stream().allMatch(facts.table()::equals);
        return accepted(new ConfigurationChange.SetAccess(method, exception || !onlyThisTable ? facts.table() : null,
            access));
    }

    private static CorrectionPolicy.Decision accepted(final ConfigurationChange change) {
        return new CorrectionPolicy.Decision(change, null);
    }

    private static CorrectionPolicy.Decision rejected(final Rejection.Code code, final String field) {
        return new CorrectionPolicy.Decision(null, new Rejection(code, field));
    }

    /**
     * What the policy needs to know.
     *
     * @param method   the port method, {@code Type.method} with the qualified name of the port
     * @param table    the table
     * @param reached  {@code true} if the method reaches the table in the use case
     * @param tables   all tables the method reaches through its adapters, before any setting
     * @param existing the setting of the method in the configuration; {@code null} if none
     */
    public record Facts(String method, String table, boolean reached, Set<String> tables, AccessOverride existing) {

        /**
         * Checks the values and copies the tables.
         *
         * @param method   not blank
         * @param table    not blank
         * @param reached  any
         * @param tables   {@code null} becomes empty
         * @param existing any
         */
        public Facts {
            if (method == null || method.isBlank() || table == null || table.isBlank()) {
                throw new IllegalArgumentException("the access needs a method and a table");
            }
            tables = tables == null ? Set.of() : Set.copyOf(new TreeSet<>(tables));
        }
    }
}
