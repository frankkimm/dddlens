package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.OutputFormats;
import de.kimmlingen.dddlens.domain.diagram.PageSettings;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Settings of the system overview from the workspace file.
 *
 * @param output         output directory, absolute
 * @param explicitOutput {@code true} if the workspace file names the output directory
 * @param language       language of the labels ({@code de} or {@code en}), or {@code null} for the default
 * @param strict         {@code true} if findings of the system count as errors
 * @param formats        formats of the system diagrams; without this setting {@link OutputFormats#DEFAULT}
 * @param svg            how the images of the system diagrams are rendered; used only with the format {@code svg}
 * @param page           diagram page of the system; written only with the format {@code svg}
 * @param useCaseDepth   how far the views of the use cases continue into other applications; 0 for not at all
 */
public record SystemSettings(Path output, boolean explicitOutput, String language, boolean strict,
        List<String> formats, ImageSettings svg, PageSettings page, int useCaseDepth) {

    /** Default depth of the continuation of the use case views into other applications. */
    public static final int DEFAULT_USE_CASE_DEPTH = 3;

    /** Name of the default output directory next to the workspace file. */
    public static final String DEFAULT_OUTPUT = "system";

    /** Format of the images. */
    public static final String SVG = "svg";

    /**
     * Validates the components and applies the defaults.
     *
     * @param output         absolute output directory
     * @param explicitOutput named in the workspace file
     * @param language       language or {@code null}
     * @param strict         strict mode
     * @param formats        formats; {@code null} becomes {@link OutputFormats#DEFAULT}
     * @param svg            image settings; {@code null} becomes the defaults
     * @param page           diagram page; {@code null} becomes the default page
     * @param useCaseDepth   depth of the continuation; not negative
     */
    public SystemSettings {
        Objects.requireNonNull(output, "output");
        if (!output.isAbsolute()) {
            throw new IllegalArgumentException("system output directory must be absolute: " + output);
        }
        output = output.normalize();
        language = language == null || language.isBlank() ? null : language.strip();
        formats = formats == null ? OutputFormats.DEFAULT : List.copyOf(formats);
        svg = svg == null ? ImageSettings.defaults() : svg;
        page = page == null ? PageSettings.defaults() : page;
        if (useCaseDepth < 0) {
            throw new IllegalArgumentException("system.useCaseDepth must not be negative: " + useCaseDepth);
        }
    }

    /**
     * Creates settings with the default depth of the continuation of the use case views.
     *
     * @param output         absolute output directory
     * @param explicitOutput named in the workspace file
     * @param language       language or {@code null}
     * @param strict         strict mode
     * @param formats        formats or {@code null}
     * @param svg            image settings or {@code null}
     * @param page           diagram page or {@code null}
     */
    public SystemSettings(final Path output, final boolean explicitOutput, final String language,
            final boolean strict, final List<String> formats, final ImageSettings svg, final PageSettings page) {
        this(output, explicitOutput, language, strict, formats, svg, page, DEFAULT_USE_CASE_DEPTH);
    }

    /**
     * Creates settings with the default formats, images and page.
     *
     * @param output         absolute output directory
     * @param explicitOutput named in the workspace file
     * @param language       language or {@code null}
     * @param strict         strict mode
     */
    public SystemSettings(final Path output, final boolean explicitOutput, final String language,
            final boolean strict) {
        this(output, explicitOutput, language, strict, null, null, null);
    }

    /**
     * Default settings for a workspace folder.
     *
     * @param directory folder of the workspace file
     * @return output {@code system/} in that folder, default language, not strict
     */
    public static SystemSettings defaults(final Path directory) {
        return new SystemSettings(directory.resolve(DEFAULT_OUTPUT), false, null, false);
    }

    /**
     * Tells whether images of the system diagrams are rendered.
     *
     * @return {@code true} with the format {@code svg}
     */
    public boolean rendersImages() {
        return formats != null && formats.contains(SVG);
    }

    /**
     * Tells whether the diagram page of the system is written.
     *
     * @return {@code true} with the format {@code svg} and the page switched on
     */
    public boolean writesPage() {
        return rendersImages() && page.enabled();
    }
}
