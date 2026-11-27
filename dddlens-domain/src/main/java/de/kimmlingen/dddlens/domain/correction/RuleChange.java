package de.kimmlingen.dddlens.domain.correction;

import java.util.Objects;

/**
 * A change of the pattern rules or the parts of an application, as the user asks for it.
 */
public sealed interface RuleChange {

    /**
     * Adds a rule.
     *
     * @param rule the rule
     */
    record AddRule(RuleSpec rule) implements RuleChange {

        /**
         * Checks the rule.
         *
         * @param rule not {@code null}
         */
        public AddRule {
            Objects.requireNonNull(rule, "rule");
        }
    }

    /**
     * Replaces a rule.
     *
     * @param index position of the rule in the configuration, from 0
     * @param rule  the new rule
     */
    record ChangeRule(int index, RuleSpec rule) implements RuleChange {

        /**
         * Checks the rule.
         *
         * @param index any
         * @param rule  not {@code null}
         */
        public ChangeRule {
            Objects.requireNonNull(rule, "rule");
        }
    }

    /**
     * Removes a rule.
     *
     * @param index position of the rule in the configuration, from 0
     */
    record RemoveRule(int index) implements RuleChange {
    }

    /**
     * Adds a part.
     *
     * @param part the part
     */
    record AddPart(PartSpec part) implements RuleChange {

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
     * Renames a part or changes its package patterns and description.
     *
     * @param name name of the part now
     * @param part the part afterwards
     */
    record ChangePart(String name, PartSpec part) implements RuleChange {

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
    record RemovePart(String name) implements RuleChange {

        /**
         * Checks the name.
         *
         * @param name not {@code null}
         */
        public RemovePart {
            Objects.requireNonNull(name, "name");
        }
    }
}
