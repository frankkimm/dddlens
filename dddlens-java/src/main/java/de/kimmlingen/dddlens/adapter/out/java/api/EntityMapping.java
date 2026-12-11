package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityPart;
import java.util.List;

/**
 * How a persistence type is mapped to its table.
 *
 * @param table     name of the table in lower case
 * @param queryName name of the type in queries
 * @param members   persistent fields in declaration order
 * @param parts     embedded keys and collection tables
 */
public record EntityMapping(String table, String queryName, List<EntityMember> members, List<EntityPart> parts) {

    /**
     * Copies the lists.
     *
     * @param table     table
     * @param queryName name in queries
     * @param members   members; {@code null} becomes empty
     * @param parts     parts; {@code null} becomes empty
     */
    public EntityMapping {
        members = members == null ? List.of() : List.copyOf(members);
        parts = parts == null ? List.of() : List.copyOf(parts);
    }
}
