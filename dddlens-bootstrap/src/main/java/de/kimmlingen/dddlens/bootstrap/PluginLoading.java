package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.adapter.out.plugins.ExtensionRegistry;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds the registry of the extensions of a run: those shipped with dddlens and those the user named. Maven
 * coordinates are resolved with their dependencies; jars of the user and their dependencies come into a class loader
 * of their own, whose parent sees dddlens.
 */
final class PluginLoading {

    /** Group of the modules of dddlens loaded on demand. */
    static final String GROUP = "de.kimmlingen.dddlens";

    /** Folder of the resource by which a module of dddlens shows that it is on the class path. */
    static final String MODULE_MARKER = "META-INF/dddlens/module/";

    /** Resource in which a module names the artifacts it needs per platform, as {@code <os>-<arch>=<coordinate>}. */
    static final String PLATFORM_ARTIFACTS = "META-INF/dddlens/platform-artifacts.properties";

    private PluginLoading() {
    }

    /**
     * Builds the registry. A module of dddlens the workspace needs but that cannot be resolved, e.g. without network
     * access, does not stop the run: the registry goes on without it and names it as unavailable, so that the part
     * of the run that needs it reports a finding. Extensions the user named must resolve.
     *
     * @param settings   extensions to load and to switch off
     * @param resolution resolution of Maven coordinates
     * @param parent     class loader of dddlens
     * @param version    version of dddlens
     * @return the registry
     * @throws DddlensException if a plugin of the user is neither a jar nor a resolvable coordinate
     */
    static ExtensionRegistry registry(final PluginSettings settings, final ArtifactResolutionPort resolution,
            final ClassLoader parent, final String version) {
        final List<PluginSettings.Plugin> load = new ArrayList<>(settings.load());
        final List<PluginSettings.Plugin> demanded = new ArrayList<>();
        for (final String module : settings.demand()) {
            // a module already on the class path of dddlens, as in the Maven plugin or in tests, is not loaded twice
            if (parent.getResource(MODULE_MARKER + module + ".properties") == null) {
                demanded.add(new PluginSettings.Plugin(GROUP + ":" + module + ":" + version, null,
                    ExtensionOrigin.ON_DEMAND));
            }
        }
        if (load.isEmpty() && demanded.isEmpty()) {
            return new ExtensionRegistry(parent, null, null, settings.disable(), version);
        }
        final Loaded loaded = new Loaded();
        final List<ArtifactCoordinate> coordinates = new ArrayList<>();
        final List<PluginSettings.Plugin> resolved = new ArrayList<>();
        final List<String> repositories = new ArrayList<>();
        for (final PluginSettings.Plugin plugin : load) {
            final Path jar = jar(plugin.artifact());
            if (jar != null) {
                loaded.external.putIfAbsent(jar, plugin.origin());
                loaded.jars.add(jar);
                continue;
            }
            coordinates.add(coordinate(plugin.artifact()));
            resolved.add(plugin);
            if (plugin.repository() != null) {
                repositories.add(plugin.repository());
            }
        }
        if (!coordinates.isEmpty()) {
            loaded.add(resolution, resolution.resolve(coordinates, List.of(), RepositorySettings.DEFAULT
                .withRemotes(repositories)), resolved, repositories);
        }
        final Map<String, String> unavailable = new LinkedHashMap<>();
        for (final PluginSettings.Plugin plugin : demanded) {
            try {
                loaded.add(resolution, resolve(resolution, List.of(coordinate(plugin.artifact())), List.of(plugin),
                    repositories), List.of(plugin), repositories);
            } catch (final DddlensException e) {
                unavailable.put(plugin.artifact(), message(e));
            }
        }
        return new ExtensionRegistry(new URLClassLoader("dddlens-plugins", urls(loaded.jars), parent),
            loaded.external, loaded.sources, settings.disable(), version, unavailable);
    }

    /** The jars found so far, with the origin and the coordinate of those the user or the workspace named. */
    private static final class Loaded {

        private final Map<Path, ExtensionOrigin> external = new LinkedHashMap<>();
        private final Map<Path, String> sources = new LinkedHashMap<>();
        private final Set<Path> jars = new LinkedHashSet<>();

        /** Takes the resolved jars of the plugins and the artifacts they need for this platform. */
        private void add(final ArtifactResolutionPort resolution, final AnalysisInput input,
                final List<PluginSettings.Plugin> plugins, final List<String> repositories) {
            for (int index = 0; index < input.analysisEntries().size(); index++) {
                final Path entry = input.analysisEntries().get(index).toAbsolutePath().normalize();
                external.putIfAbsent(entry, plugins.get(index).origin());
                sources.putIfAbsent(entry, plugins.get(index).artifact());
                jars.add(entry);
            }
            input.classpath().forEach(path -> jars.add(path.toAbsolutePath().normalize()));
            final List<ArtifactCoordinate> platform = platformArtifacts(input.analysisEntries());
            if (!platform.isEmpty()) {
                final AnalysisInput natives = resolve(resolution, platform, plugins, repositories);
                natives.analysisEntries().forEach(path -> jars.add(path.toAbsolutePath().normalize()));
                natives.classpath().forEach(path -> jars.add(path.toAbsolutePath().normalize()));
            }
        }
    }

    private static AnalysisInput resolve(final ArtifactResolutionPort resolution,
            final List<ArtifactCoordinate> coordinates, final List<PluginSettings.Plugin> plugins,
            final List<String> repositories) {
        try {
            return resolution.resolve(coordinates, List.of(), RepositorySettings.DEFAULT.withRemotes(repositories));
        } catch (final DddlensException e) {
            final List<String> demanded = plugins.stream()
                .filter(plugin -> plugin.origin() == ExtensionOrigin.ON_DEMAND)
                .map(PluginSettings.Plugin::artifact).toList();
            if (demanded.isEmpty()) {
                throw e;
            }
            throw new DddlensException(e.code(), "The workspace needs the module " + String.join(", ", demanded)
                + " of dddlens, which cannot be resolved; without network access it must be in the local Maven"
                + " repository: " + message(e), e);
        }
    }

    private static String message(final DddlensException e) {
        final String text = e.getMessage();
        return text.startsWith(e.code() + " ") ? text.substring(e.code().length() + 1) : text;
    }

    /**
     * The artifacts the resolved jars need for this platform, named in {@link #PLATFORM_ARTIFACTS}.
     *
     * @param entries the resolved jars
     * @return the coordinates
     */
    static List<ArtifactCoordinate> platformArtifacts(final List<Path> entries) {
        final List<ArtifactCoordinate> result = new ArrayList<>();
        for (final Path entry : entries) {
            if (!Files.isRegularFile(entry)) {
                continue;
            }
            try (java.util.jar.JarFile jar = new java.util.jar.JarFile(entry.toFile())) {
                final java.util.zip.ZipEntry names = jar.getEntry(PLATFORM_ARTIFACTS);
                if (names == null) {
                    continue;
                }
                final java.util.Properties properties = new java.util.Properties();
                try (java.io.InputStream in = jar.getInputStream(names)) {
                    properties.load(in);
                }
                final String coordinate = properties.getProperty(platform());
                if (coordinate != null && !coordinate.isBlank()) {
                    result.add(coordinate(coordinate.strip()));
                }
            } catch (final java.io.IOException e) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Cannot read " + entry + ": "
                    + e.getMessage(), e);
            }
        }
        return result;
    }

    /**
     * The platform of this computer as {@code <os>-<arch>}, e.g. {@code windows-amd64} or {@code darwin-arm64}.
     *
     * @return the platform
     */
    static String platform() {
        final String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        final String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        final String system = os.startsWith("windows") ? "windows" : os.startsWith("mac") || os.contains("darwin")
            ? "darwin" : "linux";
        final String processor = arch.equals("aarch64") || arch.equals("arm64") ? "arm64" : "amd64";
        return system + "-" + processor;
    }

    /**
     * A path to an existing jar, or {@code null} for a Maven coordinate.
     */
    private static Path jar(final String artifact) {
        final boolean looksLikeFile = artifact.toLowerCase(Locale.ROOT).endsWith(".jar") || artifact.contains("/")
            || artifact.contains("\\");
        if (!looksLikeFile) {
            return null;
        }
        final Path path = Path.of(artifact).toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Plugin jar not found: " + path);
        }
        return path;
    }

    private static ArtifactCoordinate coordinate(final String artifact) {
        try {
            return ArtifactCoordinate.parse(artifact);
        } catch (final IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "Plugin '" + artifact
                + "' is neither a jar nor a Maven coordinate groupId:artifactId:version: " + e.getMessage(), e);
        }
    }

    private static URL[] urls(final Set<Path> jars) {
        final List<URL> urls = new ArrayList<>();
        for (final Path jar : jars) {
            try {
                urls.add(jar.toUri().toURL());
            } catch (final MalformedURLException e) {
                throw new DddlensException(DddlensException.INVALID_INPUT, "Plugin jar " + jar + " has no address", e);
            }
        }
        return urls.toArray(URL[]::new);
    }
}
