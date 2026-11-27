package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the kind of a pattern rule: {@code class}, {@code abstract}, {@code interface}, {@code record}, {@code enum}
 * or {@code annotation}.
 */
class KindDeserializer extends JsonDeserializer<TypeKind> {

    private static final Map<String, TypeKind> KINDS = Map.of(
        "class", TypeKind.CLASS,
        "abstract", TypeKind.ABSTRACT_CLASS,
        "interface", TypeKind.INTERFACE,
        "record", TypeKind.RECORD,
        "enum", TypeKind.ENUM,
        "annotation", TypeKind.ANNOTATION);

    @Override
    public TypeKind deserialize(final JsonParser parser, final DeserializationContext context) throws IOException {
        final String value = parser.getValueAsString();
        final TypeKind kind = value == null ? null : KINDS.get(value.trim().toLowerCase(Locale.ROOT));
        if (kind == null) {
            throw context.weirdStringException(value, TypeKind.class,
                "unknown kind; expected one of " + KINDS.keySet().stream().sorted().toList());
        }
        return kind;
    }
}
