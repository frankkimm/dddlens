package de.kimmlingen.dddlens.adapter.out.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.frontend.port.out.FrontendFolderPort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.frontend.FrontendDetection;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reads the files of project folders the wizard needs for frontends: {@code package.json}, {@code angular.json} and
 * the proxy configuration of a frontend, and the configuration of a backend for its HTTP port.
 */
public class FrontendFolderAdapter implements FrontendFolderPort {

    /** Frameworks by the package that shows them. */
    private static final Map<String, String> FRAMEWORKS = Map.of("@angular/core", "angular");
    /** Keys of the HTTP port. */
    private static final List<String> PORT_KEYS = List.of("quarkus.http.port", "server.port");
    /** Profiles whose value counts, the development profile first. */
    private static final List<String> PROFILES = List.of("dev", ConfigurationValue.DEFAULT_PROFILE);
    private static final List<String> SKIPPED = List.of("node_modules", "target", "build", ".git");
    private static final int DEPTH = 6;

    private final ObjectMapper json = new ObjectMapper();
    private final ApplicationSettingsPort settings;

    /**
     * Creates the adapter.
     *
     * @param settings reader of the configuration files of a backend
     */
    public FrontendFolderAdapter(final ApplicationSettingsPort settings) {
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<FrontendDetection.Folder> frontend(final Path directory) {
        final JsonNode pkg = read(json, directory.resolve("package.json"));
        if (pkg == null) {
            return Optional.empty();
        }
        String framework = null;
        for (final Map.Entry<String, String> known : FRAMEWORKS.entrySet()) {
            if (pkg.path("dependencies").has(known.getKey()) || pkg.path("devDependencies").has(known.getKey())) {
                framework = known.getValue();
            }
        }
        if (framework == null) {
            return Optional.empty();
        }
        final Map<String, String> scripts = new LinkedHashMap<>();
        pkg.path("scripts").properties().forEach(script -> scripts.put(script.getKey(),
            script.getValue().asText()));
        return Optional.of(new FrontendDetection.Folder(framework, scripts, proxy(directory)));
    }

    /** The entries of the proxy configuration named in {@code angular.json}, or of {@code proxy.conf.json}. */
    private List<FrontendDetection.ProxyEntry> proxy(final Path directory) {
        String file = "proxy.conf.json";
        final JsonNode angular = read(json, directory.resolve("angular.json"));
        if (angular != null) {
            for (final JsonNode project : angular.path("projects")) {
                final JsonNode named = project.path("architect").path("serve").path("options").path("proxyConfig");
                if (named.isTextual()) {
                    file = named.asText();
                }
            }
        }
        final JsonNode proxy = read(json, directory.resolve(file));
        final List<FrontendDetection.ProxyEntry> entries = new ArrayList<>();
        if (proxy == null) {
            return entries;
        }
        proxy.properties().forEach(context -> {
            final JsonNode entry = context.getValue();
            String rewrite = null;
            for (final Map.Entry<String, JsonNode> rule : entry.path("pathRewrite").properties()) {
                if (rule.getKey().equals("^" + context.getKey())) {
                    rewrite = rule.getValue().asText();
                }
            }
            entries.add(new FrontendDetection.ProxyEntry(context.getKey(), entry.path("target").asText(null),
                rewrite));
        });
        return entries;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public OptionalInt httpPort(final Path directory) {
        final List<Path> folders;
        try (Stream<Path> walk = Files.walk(directory, DEPTH)) {
            folders = walk.filter(Files::isDirectory)
                .filter(folder -> folder.toString().replace('\\', '/').endsWith("src/main/resources"))
                .filter(folder -> SKIPPED.stream().noneMatch(skipped -> directory.relativize(folder).toString()
                    .replace('\\', '/').contains(skipped + "/")))
                .sorted().toList();
        } catch (final IOException | UncheckedIOException e) {
            return OptionalInt.empty();
        }
        for (final Path folder : folders) {
            final Map<String, ConfigurationValue> values = settings.read(new AnalysisInput(List.of(folder),
                List.of()));
            for (final String profile : PROFILES) {
                for (final String key : PORT_KEYS) {
                    final ConfigurationValue value = values.get(key);
                    final String port = value == null ? null : value.values().get(profile);
                    if (port != null && port.strip().matches("[0-9]{2,5}")) {
                        return OptionalInt.of(Integer.parseInt(port.strip()));
                    }
                }
            }
        }
        return OptionalInt.empty();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> frontendFolders(final Path directory) {
        final List<Path> found = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return found;
        }
        try {
            Files.walkFileTree(directory, Set.of(), DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(final Path folder, final BasicFileAttributes attributes) {
                    final Path name = folder.getFileName();
                    if (name != null && SKIPPED.contains(name.toString()) && !folder.equals(directory)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (Files.isRegularFile(folder.resolve("package.json")) && frontend(folder).isPresent()) {
                        found.add(folder);
                        // a frontend holds no further one
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path file, final IOException e) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (final IOException | UncheckedIOException e) {
            return List.of();
        }
        return found.stream().sorted().toList();
    }

    private static JsonNode read(final ObjectMapper mapper, final Path file) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return mapper.readTree(file.toFile());
        } catch (final IOException e) {
            return null;
        }
    }
}
