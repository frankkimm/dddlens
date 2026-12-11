package de.kimmlingen.dddlens.domain.usecase;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a use case does with the entries of a table, beyond reading or writing, as the names of the methods of its
 * ports tell: it adds entries, it reads entries, it consumes entries it has read by deleting or marking them. A table
 * one use case adds to and another reads and consumes is a queue between them, e.g. an outbox.
 */
public enum TableUse {

    /** Adds entries. */
    INSERTS,

    /** Reads entries. */
    READS_ENTRIES,

    /** Deletes or marks entries, e.g. as processed. */
    CONSUMES;

    private static final Pattern INSERTING = Pattern.compile(
        "(create|insert|append|add|save|persist|store|put|write|publish|enqueue|push|offer|submit|record|register"
            + "|schedule)([A-Z0-9_].*)?");

    private static final Pattern READING = Pattern.compile(
        "(find|load|get|read|fetch|list|poll|take|peek|next|select|query|stream|search|lookup)([A-Z0-9_].*)?");

    private static final Pattern CONSUMING = Pattern.compile(
        "(delete|remove|mark|purge|ack|acknowledge|complete|finish|clear|update|set|consume|poll|take|archive"
            + "|release)([A-Z0-9_].*)?");

    /**
     * Tells from the name of a method what it does with the entries of its tables.
     *
     * @param method name of the method, e.g. {@code findDue} or {@code markSent}
     * @return the uses; empty if the name tells none
     */
    public static Set<TableUse> of(final String method) {
        final Set<TableUse> result = EnumSet.noneOf(TableUse.class);
        if (method == null) {
            return Collections.unmodifiableSet(result);
        }
        if (INSERTING.matcher(method).matches()) {
            result.add(INSERTS);
        }
        if (READING.matcher(method).matches()) {
            result.add(READS_ENTRIES);
        }
        if (CONSUMING.matcher(method).matches()) {
            result.add(CONSUMES);
        }
        return Collections.unmodifiableSet(result);
    }
}
