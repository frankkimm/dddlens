package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.diagram.ImageBackground;
import de.kimmlingen.dddlens.domain.diagram.ImageIsolation;
import de.kimmlingen.dddlens.domain.diagram.ImageLayout;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import de.kimmlingen.dddlens.domain.workspace.Build;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

/**
 * Reads the formats, the rendering of the images and the diagram page of an output section and checks them against
 * each other. Every error names the file, the position and the allowed values.
 */
final class OutputSettingsReader {

    /** Formats of the output. */
    static final List<String> FORMATS = List.of("nomnoml", "plantuml", "html", DddlensConfiguration.OutputConfig.SVG);

    /** Libraries whose version can be set. */
    static final List<String> LIBRARIES = List.of("plantuml", "nomnoml", "graphviz");

    private final ObjectMapper mapper;
    private final String fileName;
    private final String text;
    private final List<String> prefix;

    /**
     * Creates the reader for one output section.
     *
     * @param mapper   the YAML mapper, for positions
     * @param fileName name of the file in messages
     * @param text     content of the file
     * @param prefix   keys of the output section from the top level, e.g. {@code output}
     */
    OutputSettingsReader(final ObjectMapper mapper, final String fileName, final String text,
            final String... prefix) {
        this.mapper = mapper;
        this.fileName = fileName;
        this.text = text;
        this.prefix = List.of(prefix);
    }

    /**
     * Checks the formats.
     *
     * @param formats formats of the section; {@code null} for the default
     * @return the formats
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} for an unknown format
     */
    List<String> formats(final List<String> formats) {
        if (formats == null) {
            return null;
        }
        for (int index = 0; index < formats.size(); index++) {
            final String format = formats.get(index);
            if (!FORMATS.contains(format)) {
                final String key = "[" + index + "]";
                throw invalid(List.of("formats", key), "formats" + key, "unknown format '" + format
                    + "'; expected one of " + String.join(", ", FORMATS));
            }
        }
        return formats;
    }

    /**
     * Reads the rendering of the images.
     *
     * @param doc the section {@code svg}; {@code null} for the defaults
     * @return the settings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} for an unknown value
     */
    ImageSettings images(final ConfigurationDocument.SvgDocument doc) {
        if (doc == null) {
            return ImageSettings.defaults();
        }
        Set<ImageSource> sources = null;
        if (doc.sources() != null) {
            sources = EnumSet.noneOf(ImageSource.class);
            for (int index = 0; index < doc.sources().size(); index++) {
                final String source = doc.sources().get(index);
                final String key = "[" + index + "]";
                sources.add(value(List.of("svg", "sources", key), "svg.sources" + key, source,
                    ImageSource::ofFileName));
            }
        }
        final Map<String, String> versions = new TreeMap<>();
        if (doc.versions() != null) {
            doc.versions().forEach((library, version) -> {
                if (!LIBRARIES.contains(library)) {
                    throw invalid(List.of("svg", "versions", library), "svg.versions." + library,
                        "unknown library '" + library + "'; expected one of " + String.join(", ", LIBRARIES));
                }
                versions.put(library, version);
            });
        }
        final Duration timeout = doc.timeout() == null ? null : value(List.of("svg", "timeout"), "svg.timeout",
            doc.timeout(), Build::parseTimeout);
        if (timeout != null && timeout.isZero()) {
            throw invalid(List.of("svg", "timeout"), "svg.timeout", "the time limit must be positive");
        }
        return new ImageSettings(sources,
            doc.layout() == null ? null : value(List.of("svg", "layout"), "svg.layout", doc.layout(),
                ImageLayout::ofFileName),
            doc.background() == null ? null : value(List.of("svg", "background"), "svg.background",
                doc.background(), ImageBackground::ofFileName),
            new TreeMap<>(versions), timeout,
            doc.isolation() == null ? null : value(List.of("svg", "isolation"), "svg.isolation", doc.isolation(),
                ImageIsolation::ofFileName), doc.cache() == null || doc.cache());
    }

    /**
     * Reads the diagram page and checks it against formats and images: the page needs the format {@code svg}, and
     * its images must be rendered.
     *
     * @param doc       the section {@code page}; {@code null} for the defaults
     * @param formats   formats of the output, {@code null} for the default
     * @param images    rendering of the images
     * @param fileNames naming scheme, for the default file name
     * @return the settings
     * @throws DddlensException with {@link DddlensException#INVALID_CONFIGURATION} for an unknown value or a
     *                          contradiction
     */
    PageSettings page(final ConfigurationDocument.PageDocument doc, final List<String> formats,
            final ImageSettings images, final String fileNames) {
        final boolean svg = formats == null || formats.contains(DddlensConfiguration.OutputConfig.SVG);
        final String defaultName = DddlensConfiguration.OutputConfig.defaultPageName(fileNames);
        if (doc == null) {
            return new PageSettings(true, defaultPage(images), defaultName);
        }
        if (Boolean.TRUE.equals(doc.enabled()) && !svg) {
            throw invalid(List.of("page", "enabled"), "page.enabled",
                "the diagram page needs the format svg in formats");
        }
        final ImageSource source = doc.source() == null ? defaultPage(images)
            : value(List.of("page", "source"), "page.source", doc.source(), ImageSource::ofFileName);
        if (svg && !images.renders(source)) {
            throw invalid(List.of("page", "source"), "page.source", "the images of " + source.fileName()
                + " are not rendered; add it to svg.sources");
        }
        return new PageSettings(doc.enabled() == null || doc.enabled(), source,
            doc.name() == null ? defaultName : doc.name());
    }

    /** The page shows PlantUML unless only nomnoml images are rendered. */
    private static ImageSource defaultPage(final ImageSettings images) {
        return images.renders(ImageSource.PLANTUML) ? ImageSource.PLANTUML : ImageSource.NOMNOML;
    }

    private <T> T value(final List<String> keys, final String name, final String value,
            final Function<String, T> parser) {
        try {
            return parser.apply(value);
        } catch (final IllegalArgumentException e) {
            throw invalid(keys, name, e.getMessage());
        }
    }

    private DddlensException invalid(final List<String> keys, final String name, final String reason) {
        final List<String> path = new ArrayList<>(prefix);
        path.addAll(keys);
        final String position = YamlLocations.valuePosition(mapper, text, path.toArray(String[]::new));
        return new DddlensException(DddlensException.INVALID_CONFIGURATION, fileName
            + (position.isEmpty() ? "" : " at " + position) + " (" + String.join(".", prefix) + "." + name + "): "
            + reason);
    }
}
