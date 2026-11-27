package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.correction.CorrectionPolicy.Decision;
import de.kimmlingen.dddlens.domain.correction.Rejection.Code;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Decides whether a change of the rules or parts is allowed and where it goes in the configuration: a new rule stands
 * before the first rule with lower priority, so that the list reads in the order the rules take effect.
 */
public final class RulePolicy {

    /**
     * Judges a change.
     *
     * @param change the change
     * @param facts  the rules and parts of the configuration now
     * @return the change of the configuration, or why it is not allowed
     */
    public Decision decide(final RuleChange change, final Facts facts) {
        Objects.requireNonNull(change, "change");
        Objects.requireNonNull(facts, "facts");
        return switch (change) {
            case RuleChange.AddRule add -> check(add.rule(), facts, -1) != null ? reject(check(add.rule(), facts, -1))
                : accept(new ConfigurationChange.InsertRule(position(add.rule(), facts), add.rule(), null));
            case RuleChange.ChangeRule rule -> !facts.hasRule(rule.index()) ? reject(new Rejection(Code.UNKNOWN_RULE,
                null)) : check(rule.rule(), facts, rule.index()) != null ? reject(check(rule.rule(), facts,
                rule.index())) : accept(new ConfigurationChange.ReplaceRule(rule.index(), rule.rule()));
            case RuleChange.RemoveRule rule -> facts.hasRule(rule.index())
                ? accept(new ConfigurationChange.RemoveRule(rule.index()))
                : reject(new Rejection(Code.UNKNOWN_RULE, null));
            case RuleChange.AddPart add -> addPart(add.part(), facts);
            case RuleChange.ChangePart part -> changePart(part, facts);
            case RuleChange.RemovePart part -> !facts.parts().contains(part.name())
                ? reject(new Rejection(Code.UNKNOWN_PART, "part"))
                : facts.related().contains(part.name()) ? reject(new Rejection(Code.PART_IN_USE, "part"))
                : accept(new ConfigurationChange.RemovePart(part.name()));
        };
    }

    /** Checks a rule against the others; the rule at {@code self} is the one being replaced. */
    private static Rejection check(final RuleSpec rule, final Facts facts, final int self) {
        if (rule.pattern() == null) {
            return new Rejection(Code.NO_PATTERN, "pattern");
        }
        if (!rule.ignore() && rule.roles().isEmpty()) {
            return new Rejection(Code.NO_ROLE, "role");
        }
        final Set<RoleFamily> families = EnumSet.noneOf(RoleFamily.class);
        for (final Role role : rule.roles()) {
            if (!families.add(role.family())) {
                return new Rejection(Code.CONFLICTING_ROLES, "role");
            }
        }
        for (int index = 0; index < facts.rules().size(); index++) {
            if (index != self && rule.id() != null && rule.id().equals(facts.rules().get(index).id())) {
                return new Rejection(Code.DUPLICATE_ID, "id");
            }
        }
        return null;
    }

    private static int position(final RuleSpec rule, final Facts facts) {
        for (int index = 0; index < facts.rules().size(); index++) {
            if (facts.rules().get(index).priority() < rule.priority()) {
                return index;
            }
        }
        return facts.rules().size();
    }

    private static Decision addPart(final PartSpec part, final Facts facts) {
        if (part.name() == null) {
            return reject(new Rejection(Code.NO_NAME, "name"));
        }
        if (facts.parts().contains(part.name())) {
            return reject(new Rejection(Code.DUPLICATE_PART, "name"));
        }
        if (part.packages().isEmpty() && part.modules().isEmpty()) {
            return reject(new Rejection(Code.NO_PACKAGES, "packages"));
        }
        return accept(new ConfigurationChange.AddPart(part));
    }

    private static Decision changePart(final RuleChange.ChangePart change, final Facts facts) {
        if (!facts.parts().contains(change.name())) {
            return reject(new Rejection(Code.UNKNOWN_PART, "part"));
        }
        if (change.part().name() == null) {
            return reject(new Rejection(Code.NO_NAME, "name"));
        }
        if (!change.part().name().equals(change.name()) && facts.parts().contains(change.part().name())) {
            return reject(new Rejection(Code.DUPLICATE_PART, "name"));
        }
        return accept(new ConfigurationChange.ChangePart(change.name(), change.part()));
    }

    private static Decision accept(final ConfigurationChange change) {
        return new Decision(change, null);
    }

    private static Decision reject(final Rejection rejection) {
        return new Decision(null, rejection);
    }

    /**
     * The rules and parts of a configuration as far as the policy needs them.
     *
     * @param rules   the rules in the order of the file
     * @param parts   names of the parts
     * @param related names of the parts that relations between parts name
     */
    public record Facts(List<Rule> rules, Set<String> parts, Set<String> related) {

        /**
         * Copies the collections.
         *
         * @param rules   {@code null} becomes empty
         * @param parts   {@code null} becomes empty
         * @param related {@code null} becomes empty
         */
        public Facts {
            rules = rules == null ? List.of() : List.copyOf(rules);
            parts = parts == null ? Set.of() : Set.copyOf(parts);
            related = related == null ? Set.of() : Set.copyOf(related);
        }

        /**
         * Tells whether there is a rule at an index.
         *
         * @param index the index
         * @return {@code true} if it exists
         */
        public boolean hasRule(final int index) {
            return index >= 0 && index < rules.size();
        }

        /**
         * A rule as far as its place matters.
         *
         * @param id       identifier as the run names it
         * @param priority priority
         */
        public record Rule(String id, int priority) {
        }
    }
}
