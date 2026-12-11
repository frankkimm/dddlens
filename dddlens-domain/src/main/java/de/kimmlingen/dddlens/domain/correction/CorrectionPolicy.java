package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.AssignPartClass;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveClassEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.UpsertClassEntry;
import de.kimmlingen.dddlens.domain.correction.Correction.AssignPart;
import de.kimmlingen.dddlens.domain.correction.Correction.AssignRole;
import de.kimmlingen.dddlens.domain.correction.Correction.Exclude;
import de.kimmlingen.dddlens.domain.correction.Correction.RemoveAssignment;
import de.kimmlingen.dddlens.domain.correction.Rejection.Code;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleFamily;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Decides whether a correction is allowed and what it changes in the configuration. The rules are those a run
 * applies: roles from the code take precedence, a type has at most one role per family, an aggregate root or entity
 * has an identity field, a repository manages an existing aggregate.
 */
public final class CorrectionPolicy {

    /** Detail naming the identity field of an aggregate root or entity. */
    public static final String IDENTITY = "identity";

    /** Detail naming the aggregate a repository manages. */
    public static final String AGGREGATE = "aggregate";

    /** Name of a field that is taken as identity without a type of its own. */
    private static final String ID = "id";

    private static final Set<Role> WITH_IDENTITY = EnumSet.of(Role.AGGREGATE_ROOT, Role.ENTITY);

    /**
     * Judges a correction.
     *
     * @param correction the correction
     * @param facts      what is known about the type and its application
     * @return the change of the configuration, or why the correction is not allowed
     */
    public Decision decide(final Correction correction, final CorrectionFacts facts) {
        Objects.requireNonNull(correction, "correction");
        Objects.requireNonNull(facts, "facts");
        if (!facts.known()) {
            return reject(Code.UNKNOWN_TYPE, null);
        }
        return switch (correction) {
            case AssignRole assign -> assign(assign, facts);
            case Exclude exclude -> facts.codeRoles().isEmpty()
                ? accept(new UpsertClassEntry(exclude.type(), List.of(), true, null, null))
                : reject(Code.CODE_ROLE, "role");
            case AssignPart part -> facts.parts().contains(part.part())
                ? accept(new AssignPartClass(part.part(), part.type()))
                : reject(Code.UNKNOWN_PART, "part");
            case RemoveAssignment remove -> facts.singleEntry()
                ? accept(new RemoveClassEntry(remove.type()))
                : reject(Code.NO_ENTRY, null);
        };
    }

    private static Decision assign(final AssignRole assign, final CorrectionFacts facts) {
        if (assign.roles().isEmpty()) {
            return reject(Code.NO_ROLE, "role");
        }
        final Set<RoleFamily> families = EnumSet.noneOf(RoleFamily.class);
        for (final Role role : assign.roles()) {
            if (!families.add(role.family())) {
                return reject(Code.CONFLICTING_ROLES, "role");
            }
        }
        if (facts.codeRoles().stream().anyMatch(code -> families.contains(code.family()))) {
            return reject(Code.CODE_ROLE, "role");
        }
        final boolean identity = assign.roles().stream().anyMatch(WITH_IDENTITY::contains);
        final boolean repository = assign.roles().contains(Role.REPOSITORY);
        for (final String detail : assign.details().keySet()) {
            if (!(IDENTITY.equals(detail) && identity) && !(AGGREGATE.equals(detail) && repository)) {
                return reject(Code.UNKNOWN_DETAIL, detail);
            }
        }
        if (identity && !hasIdentity(assign.details().get(IDENTITY), facts)) {
            return reject(Code.MISSING_IDENTITY, IDENTITY);
        }
        if (repository) {
            final String aggregate = assign.details().get(AGGREGATE);
            if (aggregate == null || !facts.aggregates().contains(TypeRef.of(aggregate))) {
                return reject(Code.UNKNOWN_AGGREGATE, AGGREGATE);
            }
        }
        // the file names only what the conventions do not give: a role they give already needs no entry
        if (assign.details().isEmpty() && !facts.singleEntry() && !facts.conventionRoles().isEmpty()
            && Set.copyOf(assign.roles()).equals(Set.copyOf(facts.conventionRoles()))) {
            return reject(Code.BY_CONVENTION, "role");
        }
        return accept(new UpsertClassEntry(assign.type(), assign.roles(), false, assign.details(), null));
    }

    /**
     * An identity field is the one named, if the type has it; without a name a field typed with an identity or a
     * field {@code id}.
     */
    private static boolean hasIdentity(final String named, final CorrectionFacts facts) {
        if (named != null) {
            return facts.fields().containsKey(named);
        }
        for (final Map.Entry<String, TypeRef> field : facts.fields().entrySet()) {
            if (ID.equals(field.getKey()) || facts.identities().contains(field.getValue())) {
                return true;
            }
        }
        return false;
    }

    private static Decision accept(final ConfigurationChange change) {
        return new Decision(change, null);
    }

    private static Decision reject(final Code code, final String field) {
        return new Decision(null, new Rejection(code, field));
    }

    /**
     * Outcome of judging a correction: exactly one of change and rejection.
     *
     * @param change    what changes in the configuration; {@code null} if rejected
     * @param rejection why not; {@code null} if accepted
     */
    public record Decision(ConfigurationChange change, Rejection rejection) {

        /**
         * Checks that exactly one is set.
         *
         * @param change    the change
         * @param rejection the rejection
         */
        public Decision {
            if ((change == null) == (rejection == null)) {
                throw new IllegalArgumentException("exactly one of change and rejection");
            }
        }

        /**
         * Tells whether the correction is allowed.
         *
         * @return {@code true} if there is a change
         */
        public boolean accepted() {
            return change != null;
        }
    }
}
