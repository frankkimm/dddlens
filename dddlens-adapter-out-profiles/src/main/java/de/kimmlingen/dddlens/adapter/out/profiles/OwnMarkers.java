package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.Map;
import java.util.Optional;

/**
 * DDD markers a project declares itself, recognised by name: an application's own interfaces or annotations such
 * as {@code shared.ValueObject} or {@code @AggregateRoot}, and those of libraries the technologies name. Markers of
 * other libraries with
 * the same name (e.g. the persistence annotation {@code Entity}) do not count.
 */
public final class OwnMarkers {

    /** Simple names of markers and the role they stand for. */
    private static final Map<String, Role> NAMES = Map.of("AggregateRoot", Role.AGGREGATE_ROOT,
        "Entity", Role.ENTITY, "DomainEntity", Role.ENTITY, "ValueObject", Role.VALUE_OBJECT,
        "DomainEvent", Role.DOMAIN_EVENT, "DomainService", Role.DOMAIN_SERVICE);

    private OwnMarkers() {
    }

    /**
     * A marker of a type and the role it stands for.
     *
     * @param role     the role
     * @param evidence what shows it
     */
    public record Marker(Role role, Evidence evidence) {
    }

    /**
     * The marker of a type: an annotation first, then a supertype at any depth.
     *
     * @param facts the types of the application
     * @param hints names the libraries whose markers count
     * @param type  the type
     * @return the marker, or empty
     */
    public static Optional<Marker> of(final TypeFacts facts, final TechnologyHints hints, final TypeRef type) {
        final TypeInfo info = facts.info(type);
        if (info == null) {
            return Optional.empty();
        }
        for (final TypeRef annotation : info.annotations()) {
            final Role role = role(facts, hints, annotation);
            if (role != null) {
                return Optional.of(new Marker(role, new Evidence(EvidenceKind.ANNOTATION, "own marker",
                    annotation.simpleName())));
            }
        }
        for (final TypeRef supertype : facts.allSupertypes(type)) {
            final Role role = role(facts, hints, supertype);
            if (role != null) {
                return Optional.of(new Marker(role, new Evidence(EvidenceKind.SUPERTYPE, "own marker",
                    supertype.simpleName())));
            }
        }
        return Optional.empty();
    }

    /**
     * Tells whether a type is a marker itself, e.g. the interface {@code ValueObject} of the application.
     *
     * @param facts the types of the application
     * @param hints names the libraries whose markers count
     * @param type  the type
     * @return {@code true} for a marker
     */
    public static boolean isMarker(final TypeFacts facts, final TechnologyHints hints, final TypeRef type) {
        return role(facts, hints, type) != null;
    }

    private static Role role(final TypeFacts facts, final TechnologyHints hints, final TypeRef marker) {
        if (!facts.inBase(marker) && !hints.marker(marker.qualifiedName())) {
            return null;
        }
        return NAMES.get(marker.simpleName());
    }
}
