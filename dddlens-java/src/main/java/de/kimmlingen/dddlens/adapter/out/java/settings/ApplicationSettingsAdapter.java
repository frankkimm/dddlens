package de.kimmlingen.dddlens.adapter.out.java.settings;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MappingIterator;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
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
        for (final Path entry : input.analysisEntries()) {
            for (final File file : files(entry)) {
                file.values().forEach((profile, values) -> {
                    final Map<String, String> target = profiles.computeIfAbsent(profile,
                        name -> new LinkedHashMap<>());
                    values.forEach(target::putIfAbsent);
                });
            }
        }
        final Map<String, Map<String, String>> byKey = new TreeMap<>();
        profiles.forEach((profile, values) -> values.forEach((key, value) -> byKey
            .computeIfAbsent(key, name -> new TreeMap<>()).put(profile, resolve(value, profile, profiles))));
        final Map<String, ConfigurationValue> result = new TreeMap<>();
        byKey.forEach((key, values) -> result.put(key, new ConfigurationValue(key, values)));
        return result;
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
        final String base = fileProfile == null ? ConfigurationValue.DEFAULT_PROFILE : fileProfile;
        final Map<String, Map<String, String>> values = new TreeMap<>();
        if ("properties".equals(name.group(2))) {
            final Properties properties = new Properties();
            try {
                properties.load(new StringReader(text));
            } catch (final IOException e) {
                return new File(fileProfile, values);
            }
            properties.stringPropertyNames().forEach(key -> put(values, base, key, properties.getProperty(key)));
            return new File(fileProfile, values);
        }
        try (MappingIterator<JsonNode> documents = yaml.readerFor(JsonNode.class).readValues(text)) {
            while (documents.hasNext()) {
                final JsonNode document = documents.next();
                if (document == null || !document.isObject()) {
                    continue;
                }
                final Map<String, String> flat = new LinkedHashMap<>();
                flatten("", document, flat);
                final List<String> documentProfiles = documentProfiles(flat);
                for (final String profile : documentProfiles.isEmpty() ? List.of(base) : documentProfiles) {
                    flat.forEach((key, value) -> {
                        if (!PROFILE_KEYS.contains(key)) {
                            put(values, profile, key, value);
                        }
                    });
                }
            }
        } catch (final IOException | RuntimeException e) {
            return new File(fileProfile, values);
        }
        return new File(fileProfile, values);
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
     * Files a value under its profile: a Quarkus key {@code %dev.name} belongs to the profile {@code dev}.
     */
    private static void put(final Map<String, Map<String, String>> values, final String profile, final String key,
            final String value) {
        String target = profile;
        String name = key;
        if (key.startsWith("%") && key.indexOf('.') > 1) {
            target = key.substring(1, key.indexOf('.'));
            name = key.substring(key.indexOf('.') + 1);
        }
        values.computeIfAbsent(target, ignored -> new LinkedHashMap<>()).putIfAbsent(name, value);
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
     */
    private record File(String fileProfile, Map<String, Map<String, String>> values) {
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
