package de.kimmlingen.dddlens.adapter.out.java.settings;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MappingIterator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ModulePomPort;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the configuration files of a Java application as Quarkus, Spring and MicroProfile name them:
 * {@code application.properties}, {@code application.yaml} and {@code application.yml} at the root of the analysed
 * entries, and their profile variants {@code application-<profile>.*}. Profiles inside a file count as well:
 * Quarkus keys and blocks {@code %profile}, Spring documents with {@code spring.config.activate.on-profile}.
 * References to other keys of the same files are resolved; references to anything else, e.g. environment
 * variables, stay as they are. The files of an entry are read once and again only after they changed.
 */
public class ApplicationSettingsAdapter implements ApplicationSettingsPort {

    /** Files read per entry, with the stamp of the entry when they were read; shared by all instances. */
    private static final Map<Path, Read> READ = new ConcurrentHashMap<>();

    private static final Pattern FILE = Pattern.compile("application(?:-([^.]+))?\\.(properties|ya?ml)");

    private static final Pattern REFERENCE = Pattern.compile("\\$\\{([^}:]+)(?::([^}]*))?}");

    private static final List<String> PROFILE_KEYS = List.of("spring.config.activate.on-profile", "spring.profiles");

    /** A key of a YAML line: indentation, a dash of a list entry and the key. */
    private static final Pattern YAML_KEY = Pattern.compile(
        "^(\\s*)(-\\s+)?(\"[^\"]*\"|'[^']*'|[^\\s:#\"'-][^:#]*?)\\s*:(?:\\s.*)?$");

    /** Folders that hold no modules of the sources. */
    private static final Set<String> SKIPPED = Set.of("src", "target", "build", "node_modules",
        "out", "bin");

    private final ObjectMapper yaml = new ObjectMapper(new YAMLFactory());

    /**
     * Creates the adapter.
     */
    public ApplicationSettingsAdapter() {
        // nothing to prepare
    }

    /** {@inheritDoc}. */
    @Override
    public Map<String, ConfigurationValue> read(final AnalysisInput input) {
        // profile -> key -> value; the files of all entries together, the first entry wins
        final Map<String, Map<String, String>> profiles = new TreeMap<>();
        // profile -> key -> place in its file, as the values
        final Map<String, Map<String, String>> places = new TreeMap<>();
        final Path root = input.provenance().sourceDirectory();
        final Map<String, String> sourcePaths = new HashMap<>();
        for (final Path entry : input.analysisEntries()) {
            for (final File file : files(entry)) {
                file.values().forEach((profile, values) -> {
                    final Map<String, String> target = profiles.computeIfAbsent(profile,
                        name -> new LinkedHashMap<>());
                    values.forEach(target::putIfAbsent);
                });
                file.places().forEach((profile, written) -> {
                    final Map<String, String> target = places.computeIfAbsent(profile,
                        name -> new LinkedHashMap<>());
                    written.forEach((key, place) -> target.putIfAbsent(key, located(entry, place, root,
                        sourcePaths)));
                });
            }
        }
        final Map<String, Map<String, String>> byKey = new TreeMap<>();
        final Map<String, Map<String, String>> placesByKey = new TreeMap<>();
        profiles.forEach((profile, values) -> values.forEach((key, value) -> {
            byKey.computeIfAbsent(key, name -> new TreeMap<>()).put(profile, resolve(value, profile, profiles));
            final String place = places.getOrDefault(profile, Map.of()).get(key);
            if (place != null) {
                placesByKey.computeIfAbsent(key, name -> new TreeMap<>()).put(profile, place);
            }
        }));
        final Map<String, ConfigurationValue> result = new TreeMap<>();
        byKey.forEach((key, values) -> result.put(key, new ConfigurationValue(key, values,
            placesByKey.get(key))));
        return result;
    }

    /**
     * Names the file of a place by its path in the repository of the application when its source is found: a folder of
     * classes, e.g. {@code target/classes}, takes its configuration files from {@code src/main/resources} of its module.
     *
     * @param entry the analysed entry the file was read from
     * @param place the place, {@code <file>:<line>}
     * @param root  the folder of the repository of the application; {@code null} if unknown
     * @return the place with the path of the file, e.g. {@code orders/src/main/resources/application.yaml:13}; the
     *         place as it was when no source is found
     */
    static String located(final Path entry, final String place, final Path root) {
        return located(entry, place, root, new HashMap<>());
    }

    /** As {@link #located(Path, String, Path)}, with the paths already found for the files of the entries. */
    private static String located(final Path entry, final String place, final Path root,
            final Map<String, String> found) {
        if (place == null || root == null || !Files.isDirectory(root) || place.lastIndexOf(':') < 1) {
            return place;
        }
        final int colon = place.lastIndexOf(':');
        final String name = place.substring(0, colon);
        final String path = found.computeIfAbsent(entry + "|" + name, key -> source(entry, name, root));
        return path.isEmpty() ? place : path + place.substring(colon);
    }

    /**
     * The path of a configuration file in the repository; empty if its source is not found. The module of the entry
     * decides: the folder of classes inside it, or for sources compiled by dddlens the folder of the module named
     * next to their classes. Otherwise the one file of that name in the sources of the repository, and of several the
     * one with the content of the file the entry holds.
     */
    private static String source(final Path entry, final String name, final Path root) {
        final Path base = root.toAbsolutePath().normalize();
        Path folder = Files.isDirectory(entry) ? entry.toAbsolutePath().normalize() : null;
        for (int up = 0; folder != null && folder.startsWith(base) && up < 4; up++) {
            final Path candidate = resources(folder, name);
            if (Files.isRegularFile(candidate)) {
                return relative(base, candidate);
            }
            folder = folder.getParent();
        }
        final Path module = compiledModule(entry);
        if (module != null && module.startsWith(base) && Files.isRegularFile(resources(module, name))) {
            return relative(base, resources(module, name));
        }
        // classes built elsewhere or an archive: the one file of that name in the sources of the repository
        final List<Path> found = sources(base, name);
        if (found.size() == 1) {
            return relative(base, found.getFirst());
        }
        final byte[] read = content(entry, name);
        final List<Path> same = read == null ? List.of() : found.stream().filter(file -> sameContent(file, read))
            .toList();
        return same.size() == 1 ? relative(base, same.getFirst()) : "";
    }

    /** The file of a name in {@code src/main/resources} of a module. */
    private static Path resources(final Path module, final String name) {
        return module.resolve("src").resolve("main").resolve("resources").resolve(name);
    }

    /** The path of a file relative to the folder of the repository, with forward slashes. */
    private static String relative(final Path base, final Path file) {
        return base.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    /**
     * The folder in the project of a module whose sources dddlens compiled: written next to their classes,
     * {@code <module>/target/classes}, as {@value ModulePomPort#MODULE_DIRECTORY_FILE}.
     *
     * @param entry the analysed entry
     * @return the folder of the module; {@code null} if the entry names none
     */
    private static Path compiledModule(final Path entry) {
        final Path target = entry.toAbsolutePath().normalize().getParent();
        if (target == null || target.getParent() == null || !Files.isDirectory(entry)) {
            return null;
        }
        final Path named = target.getParent().resolve(ModulePomPort.MODULE_DIRECTORY_FILE);
        try {
            return Files.isRegularFile(named) ? Path.of(Files.readString(named, StandardCharsets.UTF_8).strip())
                .toAbsolutePath().normalize() : null;
        } catch (final IOException | RuntimeException e) {
            // an unreadable or wrong name names no module
            return null;
        }
    }

    /** The content of the configuration file of a name in an entry, a folder or an archive; {@code null} if none. */
    private static byte[] content(final Path entry, final String name) {
        try {
            if (Files.isDirectory(entry)) {
                final Path file = entry.resolve(name);
                return Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
            }
            if (Files.isRegularFile(entry)) {
                try (ZipFile jar = new ZipFile(entry.toFile())) {
                    final ZipEntry file = jar.getEntry(name);
                    if (file == null) {
                        return null;
                    }
                    try (InputStream stream = jar.getInputStream(file)) {
                        return stream.readAllBytes();
                    }
                }
            }
        } catch (final IOException e) {
            // an unreadable entry tells no content
        }
        return null;
    }

    /** Whether a file has the given content, ignoring the line endings a checkout may have changed. */
    private static boolean sameContent(final Path file, final byte[] content) {
        try {
            return lines(Files.readAllBytes(file)).equals(lines(content));
        } catch (final IOException e) {
            return false;
        }
    }

    private static String lines(final byte[] content) {
        return new String(content, StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** The configuration files of a name in {@code src/main/resources} of the modules of a repository. */
    private static List<Path> sources(final Path base, final String name) {
        final List<Path> found = new ArrayList<>();
        final List<Path> modules = new ArrayList<>(List.of(base));
        for (int depth = 0; depth < 4 && !modules.isEmpty(); depth++) {
            final List<Path> next = new ArrayList<>();
            for (final Path module : modules) {
                final Path candidate = module.resolve("src").resolve("main").resolve("resources").resolve(name);
                if (Files.isRegularFile(candidate)) {
                    found.add(candidate);
                }
                try (var children = Files.list(module)) {
                    children.filter(Files::isDirectory).filter(child -> !SKIPPED.contains(child.getFileName()
                        .toString()) && !child.getFileName().toString().startsWith(".")).sorted().forEach(next::add);
                } catch (final IOException | java.io.UncheckedIOException e) {
                    // an unreadable folder holds no module
                }
            }
            modules.clear();
            modules.addAll(next);
        }
        return found;
    }

    /**
     * Replaces references to keys of the files by their values, in the profile or else without profile; other
     * references stay.
     */
    private static String resolve(final String value, final String profile,
            final Map<String, Map<String, String>> profiles) {
        String current = value;
        for (int depth = 0; depth < 5 && current.contains("${"); depth++) {
            final Matcher matcher = REFERENCE.matcher(current);
            final StringBuilder resolved = new StringBuilder();
            boolean changed = false;
            while (matcher.find()) {
                final String key = matcher.group(1);
                String replacement = profiles.getOrDefault(profile, Map.of()).get(key);
                if (replacement == null) {
                    replacement = profiles.getOrDefault(ConfigurationValue.DEFAULT_PROFILE, Map.of()).get(key);
                }
                if (replacement == null || replacement.contains("${" + key)) {
                    matcher.appendReplacement(resolved, Matcher.quoteReplacement(matcher.group()));
                } else {
                    matcher.appendReplacement(resolved, Matcher.quoteReplacement(replacement));
                    changed = true;
                }
            }
            matcher.appendTail(resolved);
            current = resolved.toString();
            if (!changed) {
                break;
            }
        }
        return current;
    }

    /** The files of an entry from the cache, read anew if the entry or one of its files changed. */
    private List<File> files(final Path entry) {
        final Path key = entry.toAbsolutePath().normalize();
        final String stamp = stamp(key);
        final Read known = READ.get(key);
        if (known != null && known.stamp().equals(stamp)) {
            return known.files();
        }
        final List<File> files = List.copyOf(readFiles(key));
        READ.put(key, new Read(stamp, files));
        return files;
    }

    /** Names, sizes and times of change of the configuration files of a folder, or of an archive itself. */
    private static String stamp(final Path entry) {
        final StringBuilder stamp = new StringBuilder();
        try {
            if (Files.isDirectory(entry)) {
                try (var children = Files.list(entry)) {
                    children.filter(child -> FILE.matcher(child.getFileName().toString()).matches()).sorted()
                        .forEach(child -> stamp.append(child.getFileName()).append(':').append(time(child))
                            .append(';'));
                }
            } else if (Files.isRegularFile(entry)) {
                stamp.append(time(entry));
            }
        } catch (final IOException | java.io.UncheckedIOException e) {
            return "";
        }
        return stamp.toString();
    }

    private static String time(final Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis() + "/" + Files.size(file);
        } catch (final IOException e) {
            return "?";
        }
    }

    private List<File> readFiles(final Path entry) {
        final List<File> files = new ArrayList<>();
        if (Files.isDirectory(entry)) {
            try (var children = Files.list(entry)) {
                children.filter(Files::isRegularFile).sorted().forEach(child -> {
                    final Matcher matcher = FILE.matcher(child.getFileName().toString());
                    if (matcher.matches()) {
                        try {
                            files.add(parse(matcher, Files.readString(child, StandardCharsets.UTF_8)));
                        } catch (final IOException e) {
                            // an unreadable file adds nothing
                        }
                    }
                });
            } catch (final IOException e) {
                return files;
            }
        } else if (Files.isRegularFile(entry) && entry.getFileName().toString().endsWith(".jar")) {
            try (ZipFile jar = new ZipFile(entry.toFile())) {
                jar.stream().filter(zipEntry -> !zipEntry.isDirectory() && !zipEntry.getName().contains("/"))
                    .sorted(java.util.Comparator.comparing(ZipEntry::getName)).forEach(zipEntry -> {
                        final Matcher matcher = FILE.matcher(zipEntry.getName());
                        if (matcher.matches()) {
                            try (InputStream stream = jar.getInputStream(zipEntry)) {
                                files.add(parse(matcher, new String(stream.readAllBytes(), StandardCharsets.UTF_8)));
                            } catch (final IOException e) {
                                // an unreadable entry adds nothing
                            }
                        }
                    });
            } catch (final IOException e) {
                return files;
            }
        }
        // files without profile first, so that values of profile files are not hidden
        files.sort(java.util.Comparator.comparing(file -> file.fileProfile() == null ? "" : file.fileProfile()));
        return files;
    }

    private File parse(final Matcher name, final String text) {
        final String fileProfile = name.group(1);
        final String fileName = name.group();
        final String base = fileProfile == null ? ConfigurationValue.DEFAULT_PROFILE : fileProfile;
        final Map<String, Map<String, String>> values = new TreeMap<>();
        final Map<String, Map<String, String>> places = new TreeMap<>();
        final List<String> lines = text.lines().toList();
        if ("properties".equals(name.group(2))) {
            final Properties properties = new Properties();
            try {
                properties.load(new StringReader(text));
            } catch (final IOException e) {
                return new File(fileProfile, values, places);
            }
            properties.stringPropertyNames().forEach(key -> put(values, places, base, key, properties.getProperty(
                key), place(fileName, propertyLine(lines, key))));
            return new File(fileProfile, values, places);
        }
        final List<Map<String, Integer>> segments = yamlSegments(lines);
        try (MappingIterator<JsonNode> documents = yaml.readerFor(JsonNode.class).readValues(text)) {
            while (documents.hasNext()) {
                final JsonNode document = documents.next();
                if (document == null || !document.isObject()) {
                    continue;
                }
                final Map<String, String> flat = new LinkedHashMap<>();
                flatten("", document, flat);
                final Map<String, Integer> lineOf = segments.stream().max(java.util.Comparator.comparingLong(
                    segment -> flat.keySet().stream().filter(segment::containsKey).count())).orElse(Map.of());
                final List<String> documentProfiles = documentProfiles(flat);
                for (final String profile : documentProfiles.isEmpty() ? List.of(base) : documentProfiles) {
                    flat.forEach((key, value) -> {
                        if (!PROFILE_KEYS.contains(key)) {
                            put(values, places, profile, key, value, place(fileName, lineOf.getOrDefault(key, 0)));
                        }
                    });
                }
            }
        } catch (final IOException | RuntimeException e) {
            return new File(fileProfile, values, places);
        }
        return new File(fileProfile, values, places);
    }

    private static String place(final String fileName, final int line) {
        return line > 0 ? fileName + ":" + line : null;
    }

    /** The line from 1 where a properties file names a key; 0 if not found. */
    private static int propertyLine(final List<String> lines, final String key) {
        final Pattern written = Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*[=:\\s].*$|^\\s*"
            + Pattern.quote(key) + "\\s*$");
        for (int index = 0; index < lines.size(); index++) {
            if (written.matcher(lines.get(index)).matches()) {
                return index + 1;
            }
        }
        return 0;
    }

    /**
     * Per document of a YAML text, the line from 1 of each key path, e.g. {@code shipments.queue}, as its keys are
     * nested by indentation; keys inside lists are left out.
     */
    private static List<Map<String, Integer>> yamlSegments(final List<String> lines) {
        final List<Map<String, Integer>> segments = new ArrayList<>();
        Map<String, Integer> current = new LinkedHashMap<>();
        final java.util.Deque<int[]> indents = new java.util.ArrayDeque<>();
        final java.util.Deque<String> names = new java.util.ArrayDeque<>();
        for (int index = 0; index < lines.size(); index++) {
            final String line = lines.get(index);
            if (line.startsWith("---")) {
                segments.add(current);
                current = new LinkedHashMap<>();
                indents.clear();
                names.clear();
                continue;
            }
            final Matcher key = YAML_KEY.matcher(line);
            if (!key.matches()) {
                continue;
            }
            final int indent = key.group(1).length();
            while (!indents.isEmpty() && indents.peek()[0] >= indent) {
                indents.pop();
                names.pop();
            }
            if (key.group(2) != null) {
                // an entry of a list: its keys are not addressed by a path
                indents.push(new int[] {indent});
                names.push("[]");
                continue;
            }
            indents.push(new int[] {indent});
            names.push(key.group(3).replaceAll("^[\"']|[\"']$", ""));
            final List<String> path = new ArrayList<>(names);
            java.util.Collections.reverse(path);
            if (!path.contains("[]")) {
                current.putIfAbsent(String.join(".", path), index + 1);
            }
        }
        segments.add(current);
        return segments;
    }

    private static List<String> documentProfiles(final Map<String, String> flat) {
        for (final String key : PROFILE_KEYS) {
            final String value = flat.get(key);
            if (value != null && !value.isBlank()) {
                return java.util.Arrays.stream(value.split(",")).map(String::strip)
                    .filter(profile -> !profile.isEmpty() && profile.matches("[\\w.-]+")).toList();
            }
        }
        return List.of();
    }

    /**
     * Files a value and its place under its profile: a Quarkus key {@code %dev.name} belongs to the profile
     * {@code dev}.
     */
    private static void put(final Map<String, Map<String, String>> values,
            final Map<String, Map<String, String>> places, final String profile, final String key,
            final String value, final String place) {
        String target = profile;
        String name = key;
        if (key.startsWith("%") && key.indexOf('.') > 1) {
            target = key.substring(1, key.indexOf('.'));
            name = key.substring(key.indexOf('.') + 1);
        }
        values.computeIfAbsent(target, ignored -> new LinkedHashMap<>()).putIfAbsent(name, value);
        if (place != null) {
            places.computeIfAbsent(target, ignored -> new LinkedHashMap<>()).putIfAbsent(name, place);
        }
    }

    private static void flatten(final String prefix, final JsonNode node, final Map<String, String> values) {
        if (node.isObject()) {
            node.properties().forEach(child -> flatten(prefix.isEmpty() ? child.getKey()
                : prefix + "." + child.getKey(), child.getValue(), values));
        } else if (node.isArray()) {
            final List<String> items = new ArrayList<>();
            for (int index = 0; index < node.size(); index++) {
                final JsonNode item = node.get(index);
                if (item.isValueNode()) {
                    items.add(item.asText());
                } else {
                    flatten(prefix + "[" + index + "]", item, values);
                }
            }
            if (!items.isEmpty()) {
                values.put(prefix, String.join(",", items));
            }
        } else if (node.isValueNode() && !node.isNull()) {
            values.put(prefix, node.asText());
        }
    }

    /**
     * Values of one configuration file.
     *
     * @param fileProfile profile its name gives, {@code null} for the file without profile
     * @param values      key and value per profile
     * @param places      key and place in the file per profile
     */
    private record File(String fileProfile, Map<String, Map<String, String>> values,
            Map<String, Map<String, String>> places) {
    }

    /**
     * Files of an entry as read.
     *
     * @param stamp stamp of the entry when they were read
     * @param files the files
     */
    private record Read(String stamp, List<File> files) {
    }
}
