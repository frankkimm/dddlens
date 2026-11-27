package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Whether the use cases of an application read or write, decided from what each of them reaches. A use case reads
 * when it takes a query or is a query handler; otherwise it reads when it reaches at least one reading and no writing
 * access. Accesses are tables with their access (a setting of the configuration before the access derived from
 * names), calls of outbound ports by the names of their methods, calls of other systems by their HTTP methods and
 * messages sent to channels, which write. A use case that reaches no access at all writes, as nothing shows that it
 * only reads.
 */
public final class UseCaseKinds {

    private static final UseCaseKinds NONE = new UseCaseKinds(Map.of(), List.of());

    /** Methods of ports that only read; a method whose name says neither reads nor writes shows nothing. */
    private static final Pattern READING = Pattern.compile(
        "(find|get|load|read|fetch|query|search|list|count|exists?|select|lookup|retrieve|stream|contains)([A-Z0-9_].*)?"
            + "|(is|has)[A-Z].*");

    private static final Set<String> READING_HTTP = Set.of("GET", "HEAD", "OPTIONS");

    private static final Set<String> WRITING_HTTP = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final SortedMap<TypeRef, Boolean> reading;

    private final List<TypeRef> conflicts;

    /**
     * Creates the decided kinds.
     *
     * @param reading   per use case whether it reads
     * @param conflicts use cases taking a query or being a query handler that reach a writing access
     */
    public UseCaseKinds(final Map<TypeRef, Boolean> reading, final List<TypeRef> conflicts) {
        this.reading = Collections.unmodifiableSortedMap(new TreeMap<>(Objects.requireNonNull(reading, "reading")));
        this.conflicts = List.copyOf(Objects.requireNonNull(conflicts, "conflicts"));
    }

    /**
     * Returns kinds without any decided use case: then the marks of the use cases alone decide.
     *
     * @return no kinds
     */
    public static UseCaseKinds none() {
        return NONE;
    }

    /**
     * Returns per use case whether it reads.
     *
     * @return the kinds, in the order of the use cases
     */
    public SortedMap<TypeRef, Boolean> reading() {
        return reading;
    }

    /**
     * Returns the use cases whose query or role as query handler contradicts a writing access they reach.
     *
     * @return the use cases
     */
    public List<TypeRef> conflicts() {
        return conflicts;
    }

    /**
     * Decides whether a use case reads.
     *
     * @param marked  {@code true} if it takes a query or is a query handler
     * @param reached the accesses it reaches, without {@link AccessKind#UNKNOWN}
     * @return {@code true} if it reads
     */
    public static boolean reads(final boolean marked, final Set<AccessKind> reached) {
        return marked || reached.contains(AccessKind.READ) && !reached.contains(AccessKind.WRITE);
    }

    /**
     * Tells whether a writing access contradicts the mark of a use case.
     *
     * @param marked  {@code true} if it takes a query or is a query handler
     * @param reached the accesses it reaches
     * @return {@code true} for a contradiction
     */
    public static boolean conflict(final boolean marked, final Set<AccessKind> reached) {
        return marked && reached.contains(AccessKind.WRITE);
    }

    /**
     * Tells how a method of an outbound port accesses by its name.
     *
     * @param method name of the method
     * @return writing, reading or unknown for a name that says neither
     */
    public static AccessKind ofPortMethod(final String method) {
        if (UseCaseViewService.writing(method)) {
            return AccessKind.WRITE;
        }
        return READING.matcher(method).matches() ? AccessKind.READ : AccessKind.UNKNOWN;
    }

    /**
     * Tells how a call of another system accesses by its HTTP method.
     *
     * @param method the HTTP method or {@code null}
     * @return reading for {@code GET}, {@code HEAD} and {@code OPTIONS}, writing for {@code POST}, {@code PUT},
     *         {@code PATCH} and {@code DELETE}, unknown otherwise
     */
    public static AccessKind ofHttpMethod(final String method) {
        if (method == null) {
            return AccessKind.UNKNOWN;
        }
        final String upper = method.toUpperCase(Locale.ROOT);
        if (READING_HTTP.contains(upper)) {
            return AccessKind.READ;
        }
        return WRITING_HTTP.contains(upper) ? AccessKind.WRITE : AccessKind.UNKNOWN;
    }

    /**
     * Combines two accesses: writing wins over reading, which wins over unknown.
     *
     * @param first  an access
     * @param second another access
     * @return the stronger one
     */
    public static AccessKind stronger(final AccessKind first, final AccessKind second) {
        if (first == AccessKind.WRITE || second == AccessKind.WRITE) {
            return AccessKind.WRITE;
        }
        return first == AccessKind.READ || second == AccessKind.READ ? AccessKind.READ : AccessKind.UNKNOWN;
    }

    /**
     * Collects what an outbound adapter does for a port method: its tables and database with their access, the
     * calls of other systems and the channels it sends to.
     *
     * @param step the step of the port method
     * @param into the accesses found so far; the accesses of the step are added
     * @return {@code true} if the step showed any access
     */
    public static boolean collect(final RimFacts.PortStep step, final Set<AccessKind> into) {
        boolean found = false;
        for (final Endpoint endpoint : step.endpoints()) {
            final AccessKind access = switch (endpoint.kind()) {
                case TABLE, DATABASE -> endpoint.access();
                case CHANNEL -> AccessKind.WRITE;
                default -> AccessKind.UNKNOWN;
            };
            if (access != AccessKind.UNKNOWN) {
                into.add(access);
                found = true;
            }
        }
        if (step.calls() != AccessKind.UNKNOWN) {
            into.add(step.calls());
            found = true;
        }
        return found;
    }
}
