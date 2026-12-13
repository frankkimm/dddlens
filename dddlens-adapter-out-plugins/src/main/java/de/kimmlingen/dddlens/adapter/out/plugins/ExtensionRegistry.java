package de.kimmlingen.dddlens.adapter.out.plugins;

import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionInfo;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.spi.DddlensExtension;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionContext;
import de.kimmlingen.dddlens.spi.ExtensionException;
import de.kimmlingen.dddlens.spi.SpiVersion;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeSet;

/**
 * Finds the extensions of one run with the {@link ServiceLoader}: those shipped with dddlens on its class path and
 * those of the jars the user named. Every extension is loaded once, checked (version of the extension points, unique
 * identifier) and initialised before its first use; extensions the user switched off are found but not handed out.
 */
public final class ExtensionRegistry implements ExtensionContext {

    private final ClassLoader loader;
    private final Map<Path, ExtensionOrigin> external;
    private final Map<Path, String> sources;
    private final Set<String> disabled;
    private final String dddlensVersion;
    private final Map<String, String> unavailable;
    private final Map<Class<?>, List<LoadedExtension>> byType = new LinkedHashMap<>();
    private final Map<String, LoadedExtension> byId = new LinkedHashMap<>();
    private final Set<DddlensExtension> initialised = java.util.Collections.newSetFromMap(
        new java.util.IdentityHashMap<>());

    /**
     * Creates the registry.
     *
     * @param loader         class loader that sees dddlens and the jars of the user
     * @param external       jars of the user with their origin; {@code null} for none
     * @param sources        Maven coordinates of the jars of the user, as named; {@code null} for none
     * @param disabled       identifiers of extensions the user switched off; {@code null} for none
     * @param dddlensVersion version of dddlens
     */
    public ExtensionRegistry(final ClassLoader loader, final Map<Path, ExtensionOrigin> external,
            final Map<Path, String> sources, final Set<String> disabled, final String dddlensVersion) {
        this(loader, external, sources, disabled, dddlensVersion, null);
    }

    /**
     * Creates the registry with the modules of dddlens the run needs but could not load.
     *
     * @param loader         class loader that sees dddlens and the jars of the user
     * @param external       jars of the user with their origin; {@code null} for none
     * @param sources        Maven coordinates of the jars of the user, as named; {@code null} for none
     * @param disabled       identifiers of extensions the user switched off; {@code null} for none
     * @param dddlensVersion version of dddlens
     * @param unavailable    per Maven coordinate of a module why it could not be loaded; {@code null} for none
     */
    public ExtensionRegistry(final ClassLoader loader, final Map<Path, ExtensionOrigin> external,
            final Map<Path, String> sources, final Set<String> disabled, final String dddlensVersion,
            final Map<String, String> unavailable) {
        this.unavailable = unavailable == null ? Map.of() : java.util.Collections.unmodifiableMap(
            new LinkedHashMap<>(unavailable));
        this.loader = loader;
        this.external = normalise(external);
        this.sources = sources == null ? Map.of() : normaliseKeys(sources);
        this.disabled = disabled == null ? Set.of() : Set.copyOf(disabled);
        this.dddlensVersion = dddlensVersion == null ? "" : dddlensVersion;
    }

    /**
     * Creates a registry of the extensions shipped with dddlens, all enabled.
     *
     * @param loader         class loader of dddlens
     * @param dddlensVersion version of dddlens
     * @return the registry
     */
    public static ExtensionRegistry builtIn(final ClassLoader loader, final String dddlensVersion) {
        return new ExtensionRegistry(loader, null, null, null, dddlensVersion);
    }

    @Override
    public <T extends DddlensExtension> List<T> extensions(final Class<T> type) {
        final List<T> result = new ArrayList<>();
        for (final LoadedExtension loaded : load(type)) {
            if (loaded.enabled()) {
                initialise(loaded.instance());
                result.add(type.cast(loaded.instance()));
            }
        }
        return result;
    }

    /**
     * Returns the one enabled extension of a type with an identifier.
     *
     * @param type interface of the extension
     * @param id   identifier, e.g. {@code java}
     * @param <T>  type of the extension
     * @return the extension
     * @throws ExtensionException if there is none
     */
    public <T extends DddlensExtension> T extension(final Class<T> type, final String id) {
        return extensions(type).stream().filter(extension -> extension.describe().id().equals(id)).findFirst()
            .orElseThrow(() -> new ExtensionException("no enabled extension " + id + " of the kind "
                + type.getSimpleName()));
    }

    @Override
    public <T extends DddlensExtension> List<T> switchedOff(final Class<T> type) {
        return load(type).stream().filter(loaded -> !loaded.enabled()).map(loaded -> type.cast(loaded.instance()))
            .toList();
    }

    @Override
    public List<ExtensionInfo> extensionsFound() {
        return loaded().stream().map(LoadedExtension::info).toList();
    }

    @Override
    public String dddlensVersion() {
        return dddlensVersion;
    }

    /**
     * The modules of dddlens the run needs but could not load, e.g. without network access.
     *
     * @return per Maven coordinate why it could not be loaded, in the order they were asked for
     */
    public Map<String, String> unavailable() {
        return unavailable;
    }

    /**
     * Why a module of dddlens could not be loaded.
     *
     * @param module the artifact of the module, e.g. {@code dddlens-deployment}
     * @return the reason; empty if the module was loaded or not needed
     */
    public String unavailable(final String module) {
        return unavailable.entrySet().stream().filter(entry -> entry.getKey().contains(":" + module + ":"))
            .map(Map.Entry::getValue).findFirst().orElse("");
    }

    /**
     * Returns all extensions found so far, enabled or not, sorted by identifier.
     *
     * @return the extensions
     */
    public List<LoadedExtension> loaded() {
        return byId.values().stream().sorted(Comparator.comparing(loaded -> loaded.extension().id())).toList();
    }

    /**
     * Checks that every switched off identifier belongs to an extension found so far; call it after all kinds of
     * extensions were asked for.
     *
     * @throws ExtensionException naming an unknown identifier and the known ones
     */
    public void checkDisabled() {
        final Set<String> unknown = new TreeSet<>(disabled);
        unknown.removeAll(byId.keySet());
        if (!unknown.isEmpty()) {
            throw new ExtensionException("unknown extensions to switch off: " + String.join(", ", unknown)
                + "; known are " + String.join(", ", new TreeSet<>(byId.keySet())));
        }
    }

    private synchronized List<LoadedExtension> load(final Class<?> type) {
        final List<LoadedExtension> known = byType.get(type);
        if (known != null) {
            return known;
        }
        final List<LoadedExtension> found = new ArrayList<>();
        try {
            for (final Object instance : ServiceLoader.load(type, loader)) {
                final DddlensExtension extension = (DddlensExtension) instance;
                final LoadedExtension loaded = loaded(extension);
                final LoadedExtension other = byId.get(loaded.extension().id());
                if (other != null && other.instance().getClass() != extension.getClass()) {
                    throw new ExtensionException("two extensions with the identifier " + loaded.extension().id()
                        + ": " + describe(other) + " and " + describe(loaded));
                }
                byId.putIfAbsent(loaded.extension().id(), loaded);
                found.add(byId.get(loaded.extension().id()));
            }
        } catch (final ServiceConfigurationError e) {
            throw new ExtensionException("cannot load the extensions of the kind " + type.getSimpleName() + ": "
                + e.getMessage(), e);
        }
        found.sort(Comparator.comparing(loaded -> loaded.extension().id()));
        final List<LoadedExtension> result = List.copyOf(found);
        byType.put(type, result);
        return result;
    }

    private LoadedExtension loaded(final DddlensExtension extension) {
        final Extension description;
        try {
            description = extension.describe();
        } catch (final RuntimeException e) {
            throw new ExtensionException("extension " + extension.getClass().getName() + " cannot describe itself: "
                + e.getMessage(), e);
        }
        if (!SpiVersion.supports(description.spiVersion())) {
            throw new ExtensionException("extension " + description.id() + " was built for version "
                + description.spiVersion() + " of the extension points, dddlens offers " + SpiVersion.CURRENT);
        }
        final Path jar = location(extension.getClass());
        final ExtensionOrigin origin = jar == null ? ExtensionOrigin.BUILT_IN
            : external.getOrDefault(jar, ExtensionOrigin.BUILT_IN);
        final String source = origin == ExtensionOrigin.BUILT_IN ? "" : sources.getOrDefault(jar, jar.toString());
        final Extension versioned = origin == ExtensionOrigin.BUILT_IN && description.version().isEmpty()
            ? description.withVersion(dddlensVersion) : description;
        return new LoadedExtension(versioned, origin, source, !disabled.contains(description.id()), extension);
    }

    private void initialise(final DddlensExtension extension) {
        synchronized (initialised) {
            if (!initialised.add(extension)) {
                return;
            }
        }
        try {
            extension.initialise(this);
        } catch (final ExtensionException e) {
            throw e;
        } catch (final RuntimeException e) {
            throw new ExtensionException("extension " + extension.describe().id() + " failed to start: "
                + e.getMessage(), e);
        }
    }

    private static String describe(final LoadedExtension loaded) {
        return loaded.instance().getClass().getName() + " (" + loaded.origin().label()
            + (loaded.source().isEmpty() ? "" : " " + loaded.source()) + ")";
    }

    private static Path location(final Class<?> type) {
        try {
            final CodeSource code = type.getProtectionDomain().getCodeSource();
            final URL url = code == null ? null : code.getLocation();
            return url == null ? null : Path.of(url.toURI()).toAbsolutePath().normalize();
        } catch (final URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    private static Map<Path, ExtensionOrigin> normalise(final Map<Path, ExtensionOrigin> external) {
        final Map<Path, ExtensionOrigin> result = new LinkedHashMap<>();
        if (external != null) {
            external.forEach((path, origin) -> result.put(path.toAbsolutePath().normalize(), origin));
        }
        return Map.copyOf(result);
    }

    private static Map<Path, String> normaliseKeys(final Map<Path, String> sources) {
        final Map<Path, String> result = new LinkedHashMap<>();
        sources.forEach((path, source) -> result.put(path.toAbsolutePath().normalize(), source));
        return Map.copyOf(result);
    }
}
