package de.kimmlingen.dddlens.adapter.out.maven;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A Gradle version catalog ({@code gradle/libs.versions.toml}): versions, libraries, bundles and plugins, looked up
 * by the accessor a build script uses, e.g. {@code libs.spring.boot.autoconfigure} for the alias
 * {@code spring-boot-autoconfigure}. Only the part of TOML a catalog needs is read.
 */
final class GradleVersionCatalog {

    /** A catalog without entries. */
    static final GradleVersionCatalog EMPTY = new GradleVersionCatalog(Map.of());

    private final Map<String, String> versions = new LinkedHashMap<>();
    private final Map<String, Library> libraries = new LinkedHashMap<>();
    private final Map<String, List<String>> bundles = new LinkedHashMap<>();
    private final Map<String, Plugin> plugins = new LinkedHashMap<>();

    /**
     * A library of the catalog.
     *
     * @param group   group
     * @param name    artifact
     * @param version version, or {@code null} if a platform is to provide it
     */
    record Library(String group, String name, String version) {
    }

    /**
     * A plugin of the catalog.
     *
     * @param id      plugin id
     * @param version version, or {@code null}
     */
    record Plugin(String id, String version) {
    }

    private GradleVersionCatalog(final Map<String, Map<String, Object>> tables) {
        tables.getOrDefault("versions", Map.of()).forEach((alias, value) -> {
            final String version = version(value, "");
            if (version != null) {
                versions.put(accessor(alias), version);
            }
        });
        tables.getOrDefault("libraries", Map.of()).forEach((alias, value) -> library(value)
            .ifPresent(library -> libraries.put(accessor(alias), library)));
        tables.getOrDefault("bundles", Map.of()).forEach((alias, value) -> {
            if (value instanceof List<?> list) {
                bundles.put(accessor(alias), list.stream().map(String::valueOf).map(GradleVersionCatalog::accessor)
                    .toList());
            }
        });
        tables.getOrDefault("plugins", Map.of()).forEach((alias, value) -> plugin(value)
            .ifPresent(plugin -> plugins.put(accessor(alias), plugin)));
    }

    /**
     * Reads a catalog file.
     *
     * @param file the TOML file
     * @return the catalog; {@link #EMPTY} if the file does not exist
     * @throws IOException if the file cannot be read
     */
    static GradleVersionCatalog read(final Path file) throws IOException {
        if (file == null || !Files.isRegularFile(file)) {
            return EMPTY;
        }
        return parse(Files.readString(file, StandardCharsets.UTF_8));
    }

    /**
     * Parses the text of a catalog.
     *
     * @param text TOML text
     * @return the catalog
     */
    static GradleVersionCatalog parse(final String text) {
        return new GradleVersionCatalog(new Toml(text).tables());
    }

    /**
     * Turns an alias into the accessor of a build script: dashes and underscores become dots.
     *
     * @param alias alias of the catalog
     * @return the accessor without the name of the catalog
     */
    static String accessor(final String alias) {
        return alias.replace('-', '.').replace('_', '.');
    }

    /**
     * Looks up a library.
     *
     * @param accessor accessor after the name of the catalog, e.g. {@code spring.boot}
     * @return the library, or empty
     */
    Optional<Library> library(final String accessor) {
        return Optional.ofNullable(libraries.get(accessor));
    }

    /**
     * Looks up the libraries of a bundle.
     *
     * @param accessor accessor after {@code bundles.}
     * @return the libraries that exist; empty if the bundle does not
     */
    List<Library> bundle(final String accessor) {
        return bundles.getOrDefault(accessor, List.of()).stream().map(libraries::get)
            .filter(library -> library != null).toList();
    }

    /**
     * Looks up a version.
     *
     * @param accessor accessor after {@code versions.}
     * @return the version, or empty
     */
    Optional<String> version(final String accessor) {
        return Optional.ofNullable(versions.get(accessor));
    }

    /**
     * Looks up a plugin.
     *
     * @param accessor accessor after {@code plugins.}
     * @return the plugin, or empty
     */
    Optional<Plugin> plugin(final String accessor) {
        return Optional.ofNullable(plugins.get(accessor));
    }

    /**
     * Returns all plugins of the catalog.
     *
     * @return the plugins in the order of the file
     */
    List<Plugin> plugins() {
        return List.copyOf(plugins.values());
    }

    private Optional<Library> library(final Object value) {
        if (value instanceof String text) {
            final String[] parts = text.split(":");
            return parts.length < 2 ? Optional.empty()
                : Optional.of(new Library(parts[0], parts[1], parts.length > 2 ? parts[2] : null));
        }
        if (value instanceof Map<?, ?> table) {
            String group = string(table.get("group"));
            String name = string(table.get("name"));
            final String module = string(table.get("module"));
            if (module != null && module.contains(":")) {
                group = module.substring(0, module.indexOf(':'));
                name = module.substring(module.indexOf(':') + 1);
            }
            return group == null || name == null ? Optional.empty()
                : Optional.of(new Library(group, name, version(table, "version")));
        }
        return Optional.empty();
    }

    private Optional<Plugin> plugin(final Object value) {
        if (value instanceof String text) {
            final int colon = text.indexOf(':');
            return Optional.of(colon < 0 ? new Plugin(text, null)
                : new Plugin(text.substring(0, colon), text.substring(colon + 1)));
        }
        if (value instanceof Map<?, ?> table && string(table.get("id")) != null) {
            return Optional.of(new Plugin(string(table.get("id")), version(table, "version")));
        }
        return Optional.empty();
    }

    /**
     * The version of an entry: a text, a reference or a rich version, as a value of its own or under a key.
     */
    private String version(final Object value, final String key) {
        if (value instanceof String text) {
            return key.isEmpty() ? text : null;
        }
        if (!(value instanceof Map<?, ?> table)) {
            return null;
        }
        final String prefix = key.isEmpty() ? "" : key + ".";
        if (!key.isEmpty() && table.get(key) instanceof String text) {
            return text;
        }
        final String reference = string(table.get(prefix + "ref"));
        if (reference != null) {
            return versions.get(accessor(reference));
        }
        for (final String rich : List.of("strictly", "require", "prefer")) {
            final String text = string(table.get(prefix + rich));
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    private static String string(final Object value) {
        return value instanceof String text ? text : null;
    }

    /**
     * The part of TOML a catalog uses: tables, keys (also dotted and quoted), strings, inline tables and arrays.
     * Nested keys are kept flat with dots, e.g. {@code version.ref}.
     */
    private static final class Toml {

        private final String text;
        private int index;

        Toml(final String text) {
            this.text = text;
        }

        Map<String, Map<String, Object>> tables() {
            final Map<String, Map<String, Object>> tables = new LinkedHashMap<>();
            Map<String, Object> table = tables.computeIfAbsent("", name -> new LinkedHashMap<>());
            while (skipSpace(true)) {
                final char c = text.charAt(index);
                if (c == '[') {
                    final int end = text.indexOf(']', index);
                    final String name = text.substring(index + 1, end < 0 ? text.length() : end).replace("[", "")
                        .strip();
                    table = tables.computeIfAbsent(name, key -> new LinkedHashMap<>());
                    index = end < 0 ? text.length() : end + 1;
                    skipLine();
                    continue;
                }
                final String key = key();
                if (key == null) {
                    skipLine();
                    continue;
                }
                table.put(key, value());
                skipLine();
            }
            return tables;
        }

        private static void put(final Map<String, Object> table, final String key, final Object value) {
            if (value instanceof Map<?, ?> nested) {
                // an inline table under a key of its own, e.g. version = { strictly = "1" }, stays reachable
                // flat as version.strictly; libraries keep the whole table
                nested.forEach((name, inner) -> table.put(key + "." + name, inner));
            }
            table.put(key, value);
        }

        private String key() {
            final StringBuilder key = new StringBuilder();
            while (index < text.length()) {
                final char c = text.charAt(index);
                if (c == '=') {
                    index++;
                    return key.toString().replace(" ", "");
                }
                if (c == '\n' || c == '#') {
                    return null;
                }
                if (c == '"' || c == '\'') {
                    final int end = GradleScripts.endOfString(text, index);
                    key.append(GradleScripts.unquote(text.substring(index, end)));
                    index = end;
                } else {
                    key.append(c);
                    index++;
                }
            }
            return null;
        }

        private Object value() {
            skipSpace(false);
            if (index >= text.length()) {
                return null;
            }
            final char c = text.charAt(index);
            if (c == '"' || c == '\'') {
                final int end = GradleScripts.endOfString(text, index);
                final String value = GradleScripts.unquote(text.substring(index, end));
                index = end;
                return value;
            }
            if (c == '{') {
                index++;
                final Map<String, Object> table = new LinkedHashMap<>();
                while (skipSpace(true) && text.charAt(index) != '}') {
                    if (text.charAt(index) == ',') {
                        index++;
                        continue;
                    }
                    final String key = key();
                    if (key == null) {
                        break;
                    }
                    put(table, key, value());
                }
                index++;
                return table;
            }
            if (c == '[') {
                index++;
                final List<Object> list = new ArrayList<>();
                while (skipSpace(true) && text.charAt(index) != ']') {
                    if (text.charAt(index) == ',') {
                        index++;
                        continue;
                    }
                    final int before = index;
                    list.add(value());
                    if (index == before) {
                        index++;
                    }
                }
                index++;
                return list;
            }
            final int start = index;
            while (index < text.length() && ",}]\n#".indexOf(text.charAt(index)) < 0) {
                index++;
            }
            return text.substring(start, index).strip();
        }

        /** Skips blanks, and with newlines also line breaks and comments; tells whether text is left. */
        private boolean skipSpace(final boolean newlines) {
            while (index < text.length()) {
                final char c = text.charAt(index);
                if (c == ' ' || c == '\t' || c == '\r' || newlines && c == '\n') {
                    index++;
                } else if (newlines && c == '#') {
                    skipLine();
                } else {
                    break;
                }
            }
            return index < text.length();
        }

        private void skipLine() {
            final int end = text.indexOf('\n', index);
            index = end < 0 ? text.length() : end + 1;
        }
    }
}
