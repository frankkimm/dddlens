package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Type mapped to a table of the database.
 *
 * @param type       the type
 * @param simpleName simple name
 * @param table      table name, lower case
 * @param tableOwner {@code true} if foreign keys referencing the table lead to this type; of several types mapped
 *                   to the same table only one is the owner
 * @param members    persistent fields in declaration order
 * @param parts      composite keys and collection tables of the fields, in declaration order
 */
public record PersistenceEntity(TypeRef type, String simpleName, String table, boolean tableOwner,
        List<EntityMember> members, List<EntityPart> parts) {

    /**
     * Validates the components and copies the lists.
     *
     * @param type       the type
     * @param simpleName simple name
     * @param table      table name
     * @param tableOwner target of foreign keys to the table
     * @param members    fields; {@code null} becomes empty
     * @param parts      parts; {@code null} becomes empty
     */
    public PersistenceEntity {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(simpleName, "simpleName");
        Objects.requireNonNull(table, "table");
        members = members == null ? List.of() : List.copyOf(members);
        parts = parts == null ? List.of() : List.copyOf(parts);
    }

    /**
     * Kind of a persistent field.
     */
    public enum MemberKind {
        /** Mapped to a column. */
        COLUMN,
        /** Mapped to a column that is the primary key. */
        PRIMARY_KEY,
        /** Composite key held in a type of its own. */
        EMBEDDED_KEY,
        /** Collection of values stored in a table of its own. */
        COLLECTION
    }

    /**
     * Persistent field.
     *
     * @param name   field name
     * @param type   declared type in short form
     * @param kind   kind of field
     * @param column column name; for {@link MemberKind#COLLECTION} the name of the collection table; {@code null}
     *               for {@link MemberKind#EMBEDDED_KEY}
     */
    public record EntityMember(String name, String type, MemberKind kind, String column) {

        /**
         * Validates the components.
         *
         * @param name   field name
         * @param type   declared type
         * @param kind   kind
         * @param column column or table name
         */
        public EntityMember {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(kind, "kind");
        }
    }

    /**
     * Part of a persistence type that is stored or declared separately.
     */
    public sealed interface EntityPart permits EmbeddedKey, CollectionTable {
    }

    /**
     * Composite key of a persistence type.
     *
     * @param type       type of the key
     * @param simpleName simple name of the key type
     * @param field      field of the persistence type holding the key
     * @param columns    fields of the key with their columns
     */
    public record EmbeddedKey(TypeRef type, String simpleName, String field, List<EntityMember> columns)
            implements EntityPart {

        /**
         * Validates the components and copies the list.
         *
         * @param type       key type
         * @param simpleName simple name
         * @param field      holding field
         * @param columns    columns; {@code null} becomes empty
         */
        public EmbeddedKey {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(simpleName, "simpleName");
            Objects.requireNonNull(field, "field");
            columns = columns == null ? List.of() : List.copyOf(columns);
        }
    }

    /**
     * Table holding the values of a collection field.
     *
     * @param table         table name, lower case
     * @param field         field of the persistence type
     * @param joinColumn    column referring to the owning row, {@code null} if not declared
     * @param elementColumn column holding the value
     * @param elementType   declared type of the value in short form
     */
    public record CollectionTable(String table, String field, String joinColumn, String elementColumn,
            String elementType) implements EntityPart {

        /**
         * Validates the components.
         *
         * @param table         table name
         * @param field         field
         * @param joinColumn    join column or {@code null}
         * @param elementColumn value column
         * @param elementType   value type
         */
        public CollectionTable {
            Objects.requireNonNull(table, "table");
            Objects.requireNonNull(field, "field");
            Objects.requireNonNull(elementColumn, "elementColumn");
            Objects.requireNonNull(elementType, "elementType");
        }
    }
}
