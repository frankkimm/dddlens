package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Connection of the component diagram: from a client or an external system to an offered interface, an application
 * as a whole or an external system.
 *
 * @param from   using end
 * @param to     offering end
 * @param source where the connection comes from
 */
public record InterfaceRelation(End from, End to, Source source) implements Comparable<InterfaceRelation> {

    private static final Comparator<InterfaceRelation> ORDER = Comparator
        .comparing((InterfaceRelation relation) -> relation.from().participant())
        .thenComparing(relation -> relation.from().typeName())
        .thenComparing(relation -> relation.to().participant())
        .thenComparing(relation -> relation.to().typeName());

    /**
     * Validates the components.
     *
     * @param from   using end
     * @param to     offering end
     * @param source source
     */
    public InterfaceRelation {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(source, "source");
    }

    /**
     * Whether the connection was declared in the workspace file.
     *
     * @return {@code true} if declared
     */
    public boolean declared() {
        return source instanceof Declared;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final InterfaceRelation other) {
        return ORDER.compare(this, other);
    }

    /**
     * End of a connection.
     *
     * @param participant name of the application or external system
     * @param type        client or offered interface, or {@code null} for the participant as a whole
     * @param context     bounded context of the participant the connection starts or ends at; {@code null} for
     *                    the participant as a whole
     */
    public record End(String participant, TypeRef type, String context) {

        /**
         * Validates the components.
         *
         * @param participant participant
         * @param type        type or {@code null}
         * @param context     bounded context or {@code null}
         */
        public End {
            Objects.requireNonNull(participant, "participant");
        }

        /**
         * Creates an end at the participant as a whole.
         *
         * @param participant participant
         * @param type        type or {@code null}
         */
        public End(final String participant, final TypeRef type) {
            this(participant, type, null);
        }

        /**
         * Returns this end at a bounded context.
         *
         * @param newContext the bounded context or {@code null}
         * @return the end
         */
        public End at(final String newContext) {
            return new End(participant, type, newContext);
        }

        /**
         * Qualified name of the type, empty without type; for sorting.
         *
         * @return the name
         */
        public String typeName() {
            return type == null ? "" : type.qualifiedName();
        }
    }

    /**
     * Where a connection comes from.
     */
    public sealed interface Source permits Derived, Declared {
    }

    /**
     * Derived from the code: operations of the client match operations of the interface.
     *
     * @param matches matching operations, sorted by path
     */
    public record Derived(List<OperationMatch> matches) implements Source {

        /**
         * Copies and sorts the matches.
         *
         * @param matches matches; {@code null} becomes empty
         */
        public Derived {
            matches = matches == null ? List.of() : matches.stream().sorted().toList();
        }
    }

    /**
     * Declared in the workspace file.
     *
     * @param location position of the declaration, or {@code null}
     */
    public record Declared(SourceLocation location) implements Source {
    }

    /**
     * Operation of a client that matches an operation of an offered interface.
     *
     * @param method           HTTP method
     * @param path             path of the client operation, as declared
     * @param clientOperation  name of the client operation
     * @param offeredOperation name of the offered operation
     */
    public record OperationMatch(String method, String path, String clientOperation, String offeredOperation)
            implements Comparable<OperationMatch> {

        private static final Comparator<OperationMatch> ORDER = Comparator.comparing(OperationMatch::path)
            .thenComparing(OperationMatch::method).thenComparing(OperationMatch::clientOperation)
            .thenComparing(OperationMatch::offeredOperation);

        /**
         * Validates the components.
         *
         * @param method           method
         * @param path             path
         * @param clientOperation  client operation
         * @param offeredOperation offered operation
         */
        public OperationMatch {
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(path, "path");
            Objects.requireNonNull(clientOperation, "clientOperation");
            Objects.requireNonNull(offeredOperation, "offeredOperation");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public int compareTo(final OperationMatch other) {
            return ORDER.compare(this, other);
        }
    }
}
