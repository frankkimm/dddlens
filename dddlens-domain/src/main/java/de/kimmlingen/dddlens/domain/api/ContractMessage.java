package de.kimmlingen.dddlens.domain.api;

import java.util.Locale;

/**
 * A message a contract describes. Its schemas are kept only by name; their fields are not read.
 *
 * @param name          name of the message in the contract
 * @param title         title for people, or {@code null}
 * @param payloadSchema name of the schema of its content, or {@code null}
 * @param headerSchema  name of the schema of its headers, or {@code null}
 */
public record ContractMessage(String name, String title, String payloadSchema, String headerSchema) {

    private static final String[] SUFFIXES = {"dto", "event", "message", "payload"};

    /**
     * Validates the name; blank texts become {@code null}.
     *
     * @param name          name, not blank; it is stripped
     * @param title         title or {@code null}
     * @param payloadSchema schema name or {@code null}
     * @param headerSchema  schema name or {@code null}
     */
    public ContractMessage {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a message needs a name");
        }
        name = name.strip();
        title = blankToNull(title);
        payloadSchema = blankToNull(payloadSchema);
        headerSchema = blankToNull(headerSchema);
    }

    /**
     * Tells whether a type of the code carries this message: its simple name equals the name of the message or of
     * its content schema, ignoring case and the endings {@code Dto}, {@code Event}, {@code Message} and
     * {@code Payload}.
     *
     * @param simpleName simple name of the type
     * @return {@code true} if the type carries the message
     */
    public boolean carriedBy(final String simpleName) {
        if (simpleName == null || simpleName.isBlank()) {
            return false;
        }
        final String type = normalized(simpleName);
        return type.equals(normalized(name)) || payloadSchema != null && type.equals(normalized(payloadSchema));
    }

    /**
     * Normalises a name for comparison: only the last part of a path or of a qualified name (without package, e.g. of
     * generated classes, and without enclosing types), lower case, without one of the usual endings of message types.
     *
     * @param name the name
     * @return the normalised name
     */
    static String normalized(final String name) {
        String result = name.strip();
        final int separator = Math.max(result.lastIndexOf('/'), Math.max(result.lastIndexOf('.'),
            result.lastIndexOf('$')));
        if (separator >= 0 && separator < result.length() - 1) {
            result = result.substring(separator + 1);
        }
        result = result.toLowerCase(Locale.ROOT);
        for (final String suffix : SUFFIXES) {
            if (result.length() > suffix.length() && result.endsWith(suffix)) {
                return result.substring(0, result.length() - suffix.length());
            }
        }
        return result;
    }

    private static String blankToNull(final String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
