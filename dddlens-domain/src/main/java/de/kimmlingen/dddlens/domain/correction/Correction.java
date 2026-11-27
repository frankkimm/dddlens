package de.kimmlingen.dddlens.domain.correction;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * A correction of the assignment of one type, as the user asks for it: give it roles, exclude it, put it into a part
 * or remove its single assignment. Whether it is allowed decides {@link CorrectionPolicy}.
 */
public sealed interface Correction {

    /**
     * The type the correction is about.
     *
     * @return the type
     */
    TypeRef type();

    /**
     * Gives a type roles by a single assignment, with details such as the identity field.
     *
     * @param type    the type
     * @param roles   the roles, at most one per family
     * @param details details by name, e.g. {@code identity} or {@code aggregate}
     */
    record AssignRole(TypeRef type, List<Role> roles, SortedMap<String, String> details) implements Correction {

        /**
         * Copies the roles and details.
         *
         * @param type    not {@code null}
         * @param roles   {@code null} becomes empty
         * @param details {@code null} becomes empty; empty values are dropped
         */
        public AssignRole {
            Objects.requireNonNull(type, "type");
            roles = roles == null ? List.of() : List.copyOf(roles);
            final SortedMap<String, String> copy = new TreeMap<>();
            if (details != null) {
                details.forEach((key, value) -> {
                    if (value != null && !value.isBlank()) {
                        copy.put(key, value.trim());
                    }
                });
            }
            details = Collections.unmodifiableSortedMap(copy);
        }

        /**
         * Creates an assignment of one role.
         *
         * @param type    the type
         * @param role    the role
         * @param details details by name
         * @return the correction
         */
        public static AssignRole of(final TypeRef type, final Role role, final Map<String, String> details) {
            return new AssignRole(type, List.of(role), details == null ? null : new TreeMap<>(details));
        }
    }

    /**
     * Excludes a type: it deliberately has no role.
     *
     * @param type the type
     */
    record Exclude(TypeRef type) implements Correction {

        /**
         * Checks the type.
         *
         * @param type not {@code null}
         */
        public Exclude {
            Objects.requireNonNull(type, "type");
        }
    }

    /**
     * Puts a type into a part of the application by naming it in the list of classes of that part.
     *
     * @param type the type
     * @param part name of the part
     */
    record AssignPart(TypeRef type, String part) implements Correction {

        /**
         * Checks the values.
         *
         * @param type not {@code null}
         * @param part not {@code null}
         */
        public AssignPart {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(part, "part");
        }
    }

    /**
     * Removes the single assignment of a type; rules and the code decide again.
     *
     * @param type the type
     */
    record RemoveAssignment(TypeRef type) implements Correction {

        /**
         * Checks the type.
         *
         * @param type not {@code null}
         */
        public RemoveAssignment {
            Objects.requireNonNull(type, "type");
        }
    }
}
