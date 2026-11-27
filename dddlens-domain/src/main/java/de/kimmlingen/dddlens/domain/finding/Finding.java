package de.kimmlingen.dddlens.domain.finding;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.text.MessageFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Error, warning or hint produced while building the model.
 *
 * @param category  category
 * @param severity  severity after applying strict mode
 * @param type      affected type, {@code null} if none
 * @param arguments message arguments for the pattern of the category
 */
public record Finding(FindingCategory category, Severity severity, TypeRef type, List<String> arguments)
        implements Comparable<Finding> {

    private static final Comparator<Finding> ORDER = Comparator.comparing(Finding::severity)
        .thenComparing(Finding::category)
        .thenComparing(finding -> finding.type == null ? "" : finding.type.qualifiedName())
        .thenComparing(finding -> String.join("\u0000", finding.arguments));

    /**
     * Validates the components.
     *
     * @param category  category
     * @param severity  severity
     * @param type      affected type, may be {@code null}
     * @param arguments arguments; {@code null} becomes empty
     */
    public Finding {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(severity, "severity");
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
    }

    /**
     * Creates a finding with the default severity of its category.
     *
     * @param category  category
     * @param type      affected type, may be {@code null}
     * @param arguments message arguments
     * @return the finding
     */
    public static Finding of(final FindingCategory category, final TypeRef type, final String... arguments) {
        return new Finding(category, category.severity(false), type, List.of(arguments));
    }

    /**
     * Returns the finding with the severity of strict mode applied.
     *
     * @param strict {@code true} in strict mode
     * @return the finding with adjusted severity
     */
    public Finding inMode(final boolean strict) {
        return new Finding(category, category.severity(strict), type, arguments);
    }

    /**
     * Formats the English message.
     *
     * @return the message including the error code
     */
    public String message() {
        return category.code() + " " + new MessageFormat(category.pattern(), Locale.ROOT)
            .format(arguments.toArray());
    }

    @Override
    public int compareTo(final Finding other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return severity + " " + message();
    }
}
