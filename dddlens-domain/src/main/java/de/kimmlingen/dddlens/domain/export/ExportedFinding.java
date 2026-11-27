package de.kimmlingen.dddlens.domain.export;

import java.util.Comparator;

/**
 * Finding of a model export. Two findings are the same if code, category and type agree; the message depends on the
 * language of the export and does not count.
 *
 * @param category category, e.g. {@code UNASSIGNED_IN_SCOPE}
 * @param code     error code, e.g. {@code DDDLENS-103}
 * @param severity severity, e.g. {@code WARNING}
 * @param type     affected type; {@code null} if none
 * @param message  message in the language of the export
 */
public record ExportedFinding(String category, String code, String severity, String type, String message)
        implements Comparable<ExportedFinding> {

    /** Category of a type in scope without role. */
    public static final String UNASSIGNED = "UNASSIGNED_IN_SCOPE";

    /** Severity of an error. */
    public static final String ERROR = "ERROR";

    private static final Comparator<String> TEXT = Comparator.nullsFirst(Comparator.naturalOrder());

    private static final Comparator<ExportedFinding> ORDER = Comparator.comparing(ExportedFinding::code)
        .thenComparing(ExportedFinding::category).thenComparing(ExportedFinding::type, TEXT)
        .thenComparing(ExportedFinding::severity).thenComparing(ExportedFinding::message);

    /**
     * Normalises the components.
     *
     * @param category category; {@code null} becomes empty
     * @param code     code; {@code null} becomes empty
     * @param severity severity; {@code null} becomes empty
     * @param type     type; blank becomes {@code null}
     * @param message  message; {@code null} becomes empty
     */
    public ExportedFinding {
        category = category == null ? "" : category;
        code = code == null ? "" : code;
        severity = severity == null ? "" : severity;
        type = type == null || type.isBlank() ? null : type;
        message = message == null ? "" : message;
    }

    /**
     * Returns the key that identifies the finding across languages.
     *
     * @return code, category and type
     */
    public Key key() {
        return new Key(code, category, type);
    }

    /**
     * Returns the finding for another name of its type, e.g. after the type moved to another package.
     *
     * @param newType name of the type
     * @return the renamed finding
     */
    public ExportedFinding withType(final String newType) {
        return new ExportedFinding(category, code, severity, newType, message);
    }

    /**
     * Orders by code, category, type, severity and message.
     *
     * @param other other finding
     * @return the order
     */
    @Override
    public int compareTo(final ExportedFinding other) {
        return ORDER.compare(this, other);
    }

    /**
     * Identity of a finding across languages.
     *
     * @param code     code
     * @param category category
     * @param type     type or {@code null}
     */
    public record Key(String code, String category, String type) {
    }
}
