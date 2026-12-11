package de.kimmlingen.dddlens.application.rolemodel.model;

import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Collection;
import java.util.Collections;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Types read from the analysed entries.
 *
 * @param types type information by type, sorted
 */
public record TypeInventory(SortedMap<TypeRef, TypeInfo> types) {

    /**
     * Makes the map unmodifiable.
     *
     * @param types types; {@code null} becomes empty
     */
    public TypeInventory {
        types = Collections.unmodifiableSortedMap(types == null ? new TreeMap<>() : new TreeMap<>(types));
    }

    /**
     * Creates an inventory from type information.
     *
     * @param infos type information
     * @return the inventory
     */
    public static TypeInventory of(final Collection<TypeInfo> infos) {
        final SortedMap<TypeRef, TypeInfo> types = new TreeMap<>();
        infos.forEach(info -> types.put(info.type(), info));
        return new TypeInventory(types);
    }

    /**
     * Returns the known type references.
     *
     * @return the types
     */
    public Collection<TypeRef> refs() {
        return types.keySet();
    }
}
