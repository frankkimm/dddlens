package de.kimmlingen.dddlens.adapter.out.api;

import de.kimmlingen.dddlens.application.frontend.port.out.ApiTextPort;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemNotFoundException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads descriptions of interfaces from files, from {@code META-INF/openapi.yaml} and {@code META-INF/asyncapi.yaml}
 * of jars and from addresses over HTTP(S), and the documents they refer to.
 */
public class ApiTextAdapter implements ApiTextPort {

    private static final List<String> ENTRIES = List.of("META-INF/openapi.yaml", "META-INF/openapi.yml",
        "META-INF/openapi.json");
    private static final List<String> DESCRIPTIONS = List.of("META-INF/openapi.yaml", "META-INF/openapi.yml",
        "META-INF/openapi.json", "META-INF/asyncapi.yaml", "META-INF/asyncapi.yml", "META-INF/asyncapi.json");
    private static final String JAR_SEPARATOR = "!/";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Set<String> SKIPPED = Set.of("node_modules", "target", "build", ".git", ".gradle", ".idea",
        "dist");
    /** Build output of an IDE beside a build file; elsewhere {@code out} is a package, e.g. {@code adapter/out}. */
    private static final String IDE_OUTPUT = "out";
    private static final List<String> BUILD_FILES = List.of("pom.xml", "build.gradle", "build.gradle.kts",
        "package.json");
    private static final int DEPTH = 10;
    /** The first key of an AsyncAPI document, in YAML (after comments and a document start) or JSON. */
    private static final Pattern ASYNCAPI = Pattern.compile(
        "\\A\\uFEFF?(?:[ \\t]*(?:#[^\\n]*|---[^\\n]*)?\\r?\\n)*[ \\t]*\\{?\\s*\"?asyncapi\"?[ \\t]*:");
    private static final int HEAD = 4096;

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Path> asyncApiFiles(final Path directory) {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        final List<Path> found = new ArrayList<>();
        try {
            Files.walkFileTree(directory, Set.of(), DEPTH, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(final Path folder, final BasicFileAttributes attributes) {
                    final Path name = folder.getFileName();
                    return name != null && !folder.equals(directory) && (SKIPPED.contains(name.toString())
                        || IDE_OUTPUT.equals(name.toString()) && BUILD_FILES.stream().anyMatch(build -> Files
                            .isRegularFile(folder.resolveSibling(build))))
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(final Path file, final BasicFileAttributes attributes) {
                    final String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
                    if ((name.endsWith(".yaml") || name.endsWith(".yml") || name.endsWith(".json"))
                        && asyncApi(file)) {
                        found.add(file.toAbsolutePath().normalize());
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

    /** Whether the start of a file is the first key of an AsyncAPI document. */
    private static boolean asyncApi(final Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return ASYNCAPI.matcher(new String(in.readNBytes(HEAD), StandardCharsets.UTF_8)).find();
        } catch (final IOException e) {
            return false;
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<String> descriptions(final Path archive) {
        if (!Files.isRegularFile(archive)) {
            return List.of();
        }
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            return DESCRIPTIONS.stream().filter(name -> zip.getEntry(name) != null)
                .map(name -> "jar:" + archive.toAbsolutePath().normalize().toUri() + JAR_SEPARATOR + name).toList();
        } catch (final IOException e) {
            return List.of();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> location(final String location) {
        if (location == null) {
            return Optional.empty();
        }
        try {
            if (location.startsWith("jar:")) {
                final int separator = location.indexOf(JAR_SEPARATOR);
                if (separator < 0) {
                    return Optional.empty();
                }
                return entry(Path.of(URI.create(location.substring("jar:".length(), separator))),
                    location.substring(separator + JAR_SEPARATOR.length()));
            }
            if (location.startsWith("file:")) {
                return file(Path.of(URI.create(location)));
            }
        } catch (final IllegalArgumentException | FileSystemNotFoundException e) {
            return Optional.empty();
        }
        return address(location);
    }

    private static Optional<String> entry(final Path archive, final String name) {
        if (!Files.isRegularFile(archive)) {
            return Optional.empty();
        }
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            final ZipEntry entry = zip.getEntry(name);
            if (entry == null) {
                return Optional.empty();
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> file(final Path file) {
        try {
            return Files.isRegularFile(file) ? Optional.of(Files.readString(file, StandardCharsets.UTF_8))
                : Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> archive(final Path archive) {
        if (!Files.isRegularFile(archive)) {
            return Optional.empty();
        }
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            for (final String name : ENTRIES) {
                final ZipEntry entry = zip.getEntry(name);
                if (entry != null) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        return Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
            }
            return Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<String> address(final String address) {
        final URI uri;
        try {
            uri = URI.create(address);
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
        if (!"http".equals(uri.getScheme()) && !"https".equals(uri.getScheme())) {
            return Optional.empty();
        }
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            final HttpResponse<String> response = client.send(HttpRequest.newBuilder(uri).timeout(TIMEOUT).GET()
                .build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return response.statusCode() / 100 == 2 ? Optional.of(response.body()) : Optional.empty();
        } catch (final IOException e) {
            return Optional.empty();
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }
}
