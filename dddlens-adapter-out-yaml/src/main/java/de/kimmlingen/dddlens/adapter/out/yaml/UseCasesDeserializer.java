package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * Reads {@code diagrams.useCases} as {@code true} or {@code false} or as the detailed settings; an unknown selection
 * or a size limit below one fails with the position in the file.
 */
class UseCasesDeserializer extends JsonDeserializer<ConfigurationDocument.UseCasesDocument> {

    private static final List<String> SELECTIONS = List.of("all", "writing");

    @Override
    public ConfigurationDocument.UseCasesDocument deserialize(final JsonParser parser,
            final DeserializationContext context) throws IOException {
        final JsonToken token = parser.currentToken();
        if (token == JsonToken.VALUE_TRUE || token == JsonToken.VALUE_FALSE) {
            return new ConfigurationDocument.UseCasesDocument(parser.getBooleanValue(), null, null, null, null, null);
        }
        if (token != JsonToken.START_OBJECT) {
            throw context.wrongTokenException(parser, ConfigurationDocument.UseCasesDocument.class, token,
                "diagrams.useCases: expected true, false or the settings");
        }
        final ConfigurationDocument.UseCasesDocument document = context.readValue(parser, Fields.class).document();
        if (document.select() != null && !SELECTIONS.contains(document.select().trim().toLowerCase(Locale.ROOT))) {
            throw context.weirdStringException(document.select(), String.class,
                "diagrams.useCases.select: expected one of " + String.join(", ", SELECTIONS));
        }
        if (document.maxParticipantsPerLayer() != null && document.maxParticipantsPerLayer() < 1) {
            throw context.weirdNumberException(document.maxParticipantsPerLayer(), Integer.class,
                "diagrams.useCases.maxParticipantsPerLayer must be greater than 0");
        }
        return document;
    }

    /**
     * The detailed form, read without this deserializer.
     *
     * @param enabled                 views are made
     * @param select                  selection
     * @param include                 named entries
     * @param exclude                 excluded entries
     * @param maxParticipantsPerLayer size limit
     * @param access                  access of port methods to their tables
     */
    record Fields(Boolean enabled, String select, List<String> include, List<String> exclude,
            Integer maxParticipantsPerLayer, List<ConfigurationDocument.AccessDocument> access) {

        ConfigurationDocument.UseCasesDocument document() {
            return new ConfigurationDocument.UseCasesDocument(enabled, select, include, exclude,
                maxParticipantsPerLayer, access);
        }
    }
}
