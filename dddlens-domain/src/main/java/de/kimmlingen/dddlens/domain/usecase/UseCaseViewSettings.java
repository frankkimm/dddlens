package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Settings of the use case views.
 *
 * @param enabled                 views are made; the default
 * @param select                  which use cases get a view
 * @param include                 only these entries, if any are named
 * @param exclude                 these entries never
 * @param maxParticipantsPerLayer above this number of participants in a layer the diagram condenses them
 */
public record UseCaseViewSettings(boolean enabled, UseCaseSelection select, SortedSet<TypeRef> include,
        SortedSet<TypeRef> exclude, int maxParticipantsPerLayer) {

    /** Default number of participants per layer shown in a diagram. */
    public static final int DEFAULT_MAX_PARTICIPANTS = 15;

    /**
     * Validates the components and copies the sets.
     *
     * @param enabled                 switched on
     * @param select                  selection or {@code null} for all
     * @param include                 entries or {@code null}
     * @param exclude                 entries or {@code null}
     * @param maxParticipantsPerLayer greater than zero
     */
    public UseCaseViewSettings {
        select = select == null ? UseCaseSelection.ALL : select;
        include = include == null ? new TreeSet<>() : new TreeSet<>(include);
        exclude = exclude == null ? new TreeSet<>() : new TreeSet<>(exclude);
        if (maxParticipantsPerLayer <= 0) {
            throw new IllegalArgumentException("maxParticipantsPerLayer must be greater than 0, not "
                + maxParticipantsPerLayer);
        }
    }

    /**
     * Returns the defaults: switched on, all use cases.
     *
     * @return the settings
     */
    public static UseCaseViewSettings defaults() {
        return new UseCaseViewSettings(true, UseCaseSelection.ALL, null, null, DEFAULT_MAX_PARTICIPANTS);
    }

    /**
     * Returns the settings switched off.
     *
     * @return the settings
     */
    public static UseCaseViewSettings off() {
        return new UseCaseViewSettings(false, UseCaseSelection.ALL, null, null, DEFAULT_MAX_PARTICIPANTS);
    }

    /**
     * Tells whether an entry gets a view, by name and selection.
     *
     * @param entry   the entry type
     * @param writing whether the use case writes
     * @return {@code true} if a view is made
     */
    public boolean selects(final TypeRef entry, final boolean writing) {
        Objects.requireNonNull(entry, "entry");
        if (!enabled || exclude.contains(entry) || (!include.isEmpty() && !include.contains(entry))) {
            return false;
        }
        return select == UseCaseSelection.ALL || writing;
    }

    /**
     * Returns the named entries, included and excluded.
     *
     * @return the entries
     */
    public Set<TypeRef> named() {
        final SortedSet<TypeRef> named = new TreeSet<>(include);
        named.addAll(exclude);
        return named;
    }
}
