package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * What an allowed correction changes in the configuration file; the editor of the file carries it out and leaves
 * everything else as it is.
 */
public sealed interface ConfigurationChange {

    /**
     * Adds the single assignment of a type or replaces the one it has.
     *
     * @param type    the type
     * @param roles   its roles; empty if it is excluded
     * @param ignore  {@code true} to exclude it ({@code role: IGNORE})
     * @param details details by name, e.g. {@code identity}
     * @param comment comment after the entry, e.g. {@code adopted from analysis}; {@code null} for none
     */
    record UpsertClassEntry(TypeRef type, List<Role> roles, boolean ignore, SortedMap<String, String> details,
            String comment) implements ConfigurationChange {

        /**
         * Copies the roles and details.
         *
         * @param type    not {@code null}
         * @param roles   {@code null} becomes empty
         * @param ignore  any
         * @param details {@code null} becomes empty
         * @param comment any
         */
        public UpsertClassEntry {
            Objects.requireNonNull(type, "type");
            roles = roles == null ? List.of() : List.copyOf(roles);
            details = Collections.unmodifiableSortedMap(details == null ? new TreeMap<>() : new TreeMap<>(details));
        }

        /**
         * Returns this change with a comment after the entry.
         *
         * @param text the comment without {@code #}
         * @return the change
         */
        public UpsertClassEntry withComment(final String text) {
            return new UpsertClassEntry(type, roles, ignore, details, text);
        }
    }

    /**
     * Removes the single assignment of a type.
     *
     * @param type the type
     */
    record RemoveClassEntry(TypeRef type) implements ConfigurationChange {

        /**
         * Checks the type.
         *
         * @param type not {@code null}
         */
        public RemoveClassEntry {
            Objects.requireNonNull(type, "type");
        }
    }

    /**
     * Names a type in the list of classes of a part and removes it from the lists of the other parts.
     *
     * @param part name of the part
     * @param type the type
     */
    record AssignPartClass(String part, TypeRef type) implements ConfigurationChange {

        /**
         * Checks the values.
         *
         * @param part not {@code null}
         * @param type not {@code null}
         */
        public AssignPartClass {
            Objects.requireNonNull(part, "part");
            Objects.requireNonNull(type, "type");
        }
    }

    /**
     * Inserts a rule at a position of the list of rules.
     *
     * @param position index the rule gets, from 0; the size of the list appends it
     * @param rule     the rule
     * @param comment  comment after the entry; {@code null} for none
     */
    record InsertRule(int position, RuleSpec rule, String comment) implements ConfigurationChange {

        /**
         * Checks the rule.
         *
         * @param position any
         * @param rule     not {@code null}
         * @param comment  any
         */
        public InsertRule {
            Objects.requireNonNull(rule, "rule");
        }
    }

    /**
     * Replaces the rule at an index.
     *
     * @param index index of the rule, from 0
     * @param rule  the new rule
     */
    record ReplaceRule(int index, RuleSpec rule) implements ConfigurationChange {

        /**
         * Checks the rule.
         *
         * @param index any
         * @param rule  not {@code null}
         */
        public ReplaceRule {
            Objects.requireNonNull(rule, "rule");
        }
    }

    /**
     * Removes the rule at an index.
     *
     * @param index index of the rule, from 0
     */
    record RemoveRule(int index) implements ConfigurationChange {
    }

    /**
     * Appends a part.
     *
     * @param part the part
     */
    record AddPart(PartSpec part) implements ConfigurationChange {

        /**
         * Checks the part.
         *
         * @param part not {@code null}
         */
        public AddPart {
            Objects.requireNonNull(part, "part");
        }
    }

    /**
     * Changes name, package patterns and description of a part; relations naming it follow a new name.
     *
     * @param name name of the part now
     * @param part the part afterwards
     */
    record ChangePart(String name, PartSpec part) implements ConfigurationChange {

        /**
         * Checks the values.
         *
         * @param name not {@code null}
         * @param part not {@code null}
         */
        public ChangePart {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(part, "part");
        }
    }

    /**
     * Removes a part.
     *
     * @param name name of the part
     */
    record RemovePart(String name) implements ConfigurationChange {

        /**
         * Checks the name.
         *
         * @param name not {@code null}
         */
        public RemovePart {
            Objects.requireNonNull(name, "name");
        }
    }

    /**
     * Sets or removes the access of a port method to its tables under {@code diagrams.useCases.access}: for all its
     * tables, or as an exception for one table. An entry left without access and exceptions is removed.
     *
     * @param method the port method as written in the configuration, {@code Type.method}
     * @param table  the table of an exception; {@code null} for the access of the method
     * @param access {@code read}, {@code write} or {@code none}; {@code null} to remove the setting
     */
    record SetAccess(String method, String table, String access) implements ConfigurationChange {

        /**
         * Checks the method and the value.
         *
         * @param method not blank
         * @param table  table or {@code null}
         * @param access {@code read}, {@code write}, {@code none} or {@code null}
         */
        public SetAccess {
            if (method == null || method.isBlank()) {
                throw new IllegalArgumentException("the access needs a method");
            }
            if (access != null && !List.of("read", "write", "none").contains(access)) {
                throw new IllegalArgumentException("access must be read, write or none, not " + access);
            }
        }
    }

    /**
     * Assigns a message of a process to a channel of the application or to a contract channel under
     * {@code processes.messages}; an entry for the same message is replaced.
     *
     * @param message  name of the message
     * @param channel  name of the channel; {@code null} for a contract channel
     * @param contract key of the contract channel; {@code null} for a channel
     */
    record SetProcessMessage(String message, String channel, String contract) implements ConfigurationChange {

        /**
         * Checks that the message and exactly one target are given.
         *
         * @param message  not blank
         * @param channel  channel or {@code null}
         * @param contract contract channel or {@code null}
         */
        public SetProcessMessage {
            if (message == null || message.isBlank()) {
                throw new IllegalArgumentException("the assignment needs a message");
            }
            if ((channel == null || channel.isBlank()) == (contract == null || contract.isBlank())) {
                throw new IllegalArgumentException("the assignment needs either a channel or a contract channel");
            }
        }
    }
}
