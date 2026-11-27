package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import de.kimmlingen.dddlens.domain.role.Role;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads {@code role} as a single name or a list of names, including aliases and {@code IGNORE}; unknown names fail
 * with the position in the file.
 */
class RolesDeserializer extends JsonDeserializer<ConfigurationDocument.RoleList> {

    private static final String IGNORE = "IGNORE";

    @Override
    public ConfigurationDocument.RoleList deserialize(final JsonParser parser, final DeserializationContext context)
            throws IOException {
        final List<String> names = new ArrayList<>();
        if (parser.currentToken() == JsonToken.START_ARRAY) {
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                names.add(parser.getValueAsString());
            }
        } else {
            names.add(parser.getValueAsString());
        }
        final List<Role> roles = new ArrayList<>();
        boolean ignore = false;
        for (final String name : names) {
            if (name != null && IGNORE.equals(name.trim().toUpperCase(Locale.ROOT))) {
                ignore = true;
                continue;
            }
            roles.add(Role.parse(name).orElseThrow(() -> context.weirdStringException(name, Role.class,
                "unknown role; expected one of " + java.util.Arrays.toString(Role.values())
                    + ", the aliases IN_PORT, OUT_PORT, IN_ADAPTER, OUT_ADAPTER or IGNORE")));
        }
        return new ConfigurationDocument.RoleList(roles, ignore);
    }
}
