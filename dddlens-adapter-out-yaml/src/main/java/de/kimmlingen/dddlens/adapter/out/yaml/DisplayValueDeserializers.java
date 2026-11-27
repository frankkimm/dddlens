package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import de.kimmlingen.dddlens.domain.diagram.DisplayProfile;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.diagram.VersionDisplay;
import java.io.IOException;
import java.util.function.Function;

/**
 * Reads the values of the display options; an unknown value is reported with line, column and the allowed values.
 */
final class DisplayValueDeserializers {

    private DisplayValueDeserializers() {
    }

    /**
     * Reads a value with a parser of the domain that rejects unknown values with an {@link IllegalArgumentException}.
     *
     * @param <T> type of the value
     */
    abstract static class Value<T> extends JsonDeserializer<T> {

        private final Class<T> type;

        private final Function<String, T> parser;

        /**
         * Creates the deserializer.
         *
         * @param type   type of the value
         * @param parser parser of the value
         */
        Value(final Class<T> type, final Function<String, T> parser) {
            this.type = type;
            this.parser = parser;
        }

        @Override
        public T deserialize(final JsonParser jsonParser, final DeserializationContext context) throws IOException {
            final String value = jsonParser.getValueAsString();
            try {
                return parser.apply(value);
            } catch (final IllegalArgumentException e) {
                throw context.weirdStringException(value, type, e.getMessage());
            }
        }
    }

    /**
     * Reads {@code legendLayout}.
     */
    static final class LegendLayoutValue extends Value<LegendLayout> {

        /**
         * Creates the deserializer.
         */
        LegendLayoutValue() {
            super(LegendLayout.class, LegendLayout::ofFileName);
        }
    }

    /**
     * Reads {@code layout}.
     */
    static final class LayoutValue extends Value<String> {

        /**
         * Creates the deserializer.
         */
        LayoutValue() {
            super(String.class, DisplayProfile::layoutOf);
        }
    }

    /**
     * Reads {@code origin}.
     */
    static final class OriginValue extends Value<OriginDisplay> {

        /**
         * Creates the deserializer.
         */
        OriginValue() {
            super(OriginDisplay.class, OriginDisplay::ofFileName);
        }
    }

    /**
     * Reads {@code versions}.
     */
    static final class VersionsValue extends Value<VersionDisplay> {

        /**
         * Creates the deserializer.
         */
        VersionsValue() {
            super(VersionDisplay.class, VersionDisplay::ofFileName);
        }
    }
}
