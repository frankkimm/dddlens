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

    private PluginLoading() {
    }

    /**
     * Builds the registry.
     *
     * @param settings   extensions to load and to switch off
     * @param resolution resolution of Maven coordinates
     * @param parent     class loader of dddlens
     * @param version    version of dddlens
     * @return the registry
     * @throws DddlensException if a plugin is neither a jar nor a resolvable coordinate
     */
    static ExtensionRegistry registry(final PluginSettings settings, final ArtifactResolutionPort resolution,
            final ClassLoader parent, final String version) {
        if (settings.load().isEmpty()) {
            return new ExtensionRegistry(parent, null, null, settings.disable(), version);
        }
        final Map<Path, ExtensionOrigin> external = new LinkedHashMap<>();
        final Map<Path, String> sources = new LinkedHashMap<>();
        final Set<Path> jars = new LinkedHashSet<>();
        final List<ArtifactCoordinate> coordinates = new ArrayList<>();
        final List<PluginSettings.Plugin> resolved = new ArrayList<>();
        final List<String> repositories = new ArrayList<>();
        for (final PluginSettings.Plugin plugin : settings.load()) {
            final Path jar = jar(plugin.artifact());
            if (jar != null) {
                external.putIfAbsent(jar, plugin.origin());
                jars.add(jar);
                continue;
            }
            coordinates.add(coordinate(plugin.artifact()));
            resolved.add(plugin);
            if (plugin.repository() != null) {
                repositories.add(plugin.repository());
            }
        }
        if (!coordinates.isEmpty()) {
            final AnalysisInput input = resolution.resolve(coordinates, List.of(),
                RepositorySettings.DEFAULT.withRemotes(repositories));
            for (int index = 0; index < input.analysisEntries().size(); index++) {
                final Path entry = input.analysisEntries().get(index).toAbsolutePath().normalize();
                external.putIfAbsent(entry, resolved.get(index).origin());
                sources.putIfAbsent(entry, resolved.get(index).artifact());
                jars.add(entry);
            }
            input.classpath().forEach(path -> jars.add(path.toAbsolutePath().normalize()));
        }
        return new ExtensionRegistry(new URLClassLoader("dddlens-plugins", urls(jars), parent), external, sources,
            settings.disable(), version);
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
