package de.kimmlingen.dddlens.domain.documentation;

import java.util.List;
import java.util.Objects;

/**
 * A text of a page: a fixed text by its key, translated by the format, or a literal from the model, e.g. a name.
 *
 * @param key       key of a fixed text; {@code null} for a literal
 * @param arguments arguments of the fixed text, inserted for {@code {0}}, {@code {1}}, …
 * @param literal   the literal; {@code null} for a fixed text
 */
public record Text(TextKey key, List<String> arguments, String literal) {

    /**
     * Validates that exactly one of key and literal is given and copies the arguments.
     *
     * @param key       key or {@code null}
     * @param arguments arguments or {@code null}
     * @param literal   literal or {@code null}
     */
    public Text {
        if ((key == null) == (literal == null)) {
            throw new IllegalArgumentException("A text has either a key or a literal");
        }
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
    }

    /**
     * Creates a fixed text.
     *
     * @param key       its key
     * @param arguments its arguments
     * @return the text
     */
    public static Text of(final TextKey key, final String... arguments) {
        return new Text(Objects.requireNonNull(key, "key"), List.of(arguments), null);
    }

    /**
     * Creates a literal text.
     *
     * @param literal the literal
     * @return the text
     */
    public static Text literal(final String literal) {
        return new Text(null, null, Objects.requireNonNull(literal, "literal"));
    }
}
