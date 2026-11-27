package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collections;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Content of a domain diagram: the types it centres on, all types it shows and the aggregates it only refers to.
 *
 * @param focus      types the diagram centres on; empty for an overview
 * @param included   all types shown, including the focus and the content of the aggregate frames
 * @param referenced aggregate roots of other aggregates that types of the diagram refer to by identity, not shown
 *                   with their content
 */
public record DiagramScope(SortedSet<TypeRef> focus, SortedSet<TypeRef> included, SortedSet<TypeRef> referenced) {

    /**
     * Copies the sets and makes them unmodifiable.
     *
     * @param focus      focus types; {@code null} becomes empty
     * @param included   shown types; {@code null} becomes empty
     * @param referenced referred aggregates; {@code null} becomes empty
     */
    public DiagramScope {
        focus = copy(focus);
        included = copy(included);
        referenced = copy(referenced);
    }

    /**
     * Tells whether the diagram shows a type.
     *
     * @param type the type
     * @return {@code true} if the type is included
     */
    public boolean shows(final TypeRef type) {
        return included.contains(type);
    }

    private static SortedSet<TypeRef> copy(final SortedSet<TypeRef> types) {
        return Collections.unmodifiableSortedSet(types == null ? new TreeSet<>() : new TreeSet<>(types));
    }
}
