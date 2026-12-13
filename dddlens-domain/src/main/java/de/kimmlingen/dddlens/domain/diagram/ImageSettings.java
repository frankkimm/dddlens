package de.kimmlingen.dddlens.domain.diagram;

import java.time.Duration;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * How the images of the diagrams are rendered.
 *
 * @param sources    text forms rendered to images
 * @param layout     layout engine of the PlantUML images
 * @param background background of the images
 * @param versions   versions of the rendering libraries that replace the defaults of the renderers, by library name
 *                   ({@code plantuml}, {@code nomnoml}, {@code graphviz})
 * @param timeout    time limit for one diagram
 * @param isolation  how the renderers are separated from the build
 * @param cache      {@code true} to keep images of process models in the cache of the user and take them from there
 */
public record ImageSettings(Set<ImageSource> sources, ImageLayout layout, ImageBackground background,
        SortedMap<String, String> versions, Duration timeout, ImageIsolation isolation, boolean cache) {

    /** Default time limit for one diagram. */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    /** Text forms rendered to images unless named: both, so that the overview page switches between them. */
    public static final Set<ImageSource> DEFAULT_SOURCES = Collections.unmodifiableSet(EnumSet.of(ImageSource.PLANTUML,
        ImageSource.NOMNOML));

    /**
     * Applies the defaults and makes the collections unmodifiable.
     *
     * @param sources    text forms; {@code null} or empty becomes {@link #DEFAULT_SOURCES}, PlantUML and nomnoml
     * @param layout     layout engine; {@code null} becomes {@link ImageLayout#GRAPHVIZ}
     * @param background background; {@code null} becomes {@link ImageBackground#WHITE}
     * @param versions   versions; {@code null} becomes empty
     * @param timeout    time limit; {@code null} becomes 60 seconds; must be positive
     * @param isolation  isolation; {@code null} becomes {@link ImageIsolation#PROCESS}
     * @param cache      whether the cache is used
     */
    public ImageSettings {
        sources = sources == null || sources.isEmpty() ? DEFAULT_SOURCES
            : Collections.unmodifiableSet(EnumSet.copyOf(sources));
        layout = layout == null ? ImageLayout.GRAPHVIZ : layout;
        background = background == null ? ImageBackground.WHITE : background;
        versions = Collections.unmodifiableSortedMap(versions == null ? new TreeMap<>() : new TreeMap<>(versions));
        timeout = timeout == null ? DEFAULT_TIMEOUT : timeout;
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("timeout must be positive: " + timeout);
        }
        isolation = isolation == null ? ImageIsolation.PROCESS : isolation;
    }

    /**
     * Creates settings that use the cache.
     *
     * @param sources    see the components
     * @param layout     see the components
     * @param background see the components
     * @param versions   see the components
     * @param timeout    see the components
     * @param isolation  see the components
     */
    public ImageSettings(final Set<ImageSource> sources, final ImageLayout layout, final ImageBackground background,
            final SortedMap<String, String> versions, final Duration timeout, final ImageIsolation isolation) {
        this(sources, layout, background, versions, timeout, isolation, true);
    }

    /**
     * Returns the settings without the cache, e.g. for {@code --no-cache}.
     *
     * @return the copy
     */
    public ImageSettings withoutCache() {
        return new ImageSettings(sources, layout, background, versions, timeout, isolation, false);
    }

    /**
     * Returns the settings with all defaults: PlantUML and nomnoml images, PlantUML laid out by Graphviz, on white
     * background.
     *
     * @return the default settings
     */
    public static ImageSettings defaults() {
        return new ImageSettings(null, null, null, null, null, null);
    }

    /**
     * Tells whether images are rendered from the given text form.
     *
     * @param source the text form
     * @return {@code true} if the source is selected
     */
    public boolean renders(final ImageSource source) {
        return sources.contains(Objects.requireNonNull(source, "source"));
    }

    /**
     * Returns the version of a library that replaces the default of the renderer.
     *
     * @param library name of the library
     * @return the version, {@code null} for the default
     */
    public String version(final String library) {
        return versions.get(library);
    }
}
