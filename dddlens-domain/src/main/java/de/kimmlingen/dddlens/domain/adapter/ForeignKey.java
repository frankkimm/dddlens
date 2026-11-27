package de.kimmlingen.dddlens.domain.adapter;

import java.util.Locale;

/**
 * Foreign key between two tables, as declared by a database schema migration.
 *
 * @param name              constraint name, may be {@code null}
 * @param baseTable         table holding the foreign key columns, lower case
 * @param baseColumns       foreign key columns, comma separated
 * @param referencedTable   referenced table, lower case
 * @param referencedColumns referenced columns, comma separated
 */
public record ForeignKey(String name, String baseTable, String baseColumns, String referencedTable,
        String referencedColumns) {

    /**
     * Writes the table names in lower case, because schema tools and JPA compare them case-insensitively.
     *
     * @param name              constraint name
     * @param baseTable         table with the foreign key columns; required
     * @param baseColumns       foreign key columns
     * @param referencedTable   referenced table; required
     * @param referencedColumns referenced columns
     */
    public ForeignKey {
        if (baseTable == null || referencedTable == null) {
            throw new IllegalArgumentException("A foreign key needs a base table and a referenced table.");
        }
        baseTable = baseTable.toLowerCase(Locale.ROOT);
        referencedTable = referencedTable.toLowerCase(Locale.ROOT);
    }
}
