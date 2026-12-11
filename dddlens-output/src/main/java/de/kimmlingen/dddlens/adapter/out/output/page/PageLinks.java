package de.kimmlingen.dddlens.adapter.out.output.page;

import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramFiles;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageContext;
import de.kimmlingen.dddlens.domain.documentation.EmbedMode;

/**
 * Resolves the targets of links and diagrams of a page against the files of the run. A link is an anchor of the page
 * ({@code #…}), a diagram ({@code diagram:<id>}), another page ({@code page:<id>}) or a relative path.
 */
public final class PageLinks {

    /** Number of rows above which a table is folded. */
    public static final int FOLD_ABOVE = 25;

    private static final String DIAGRAM = "diagram:";

    private static final String PAGE = "page:";

    private PageLinks() {
    }

    /**
     * Resolves a link.
     *
     * @param link    the link of a cell
     * @param context the files of the run
     * @return the target, {@code null} when it does not exist
     */
    public static String target(final String link, final PageContext context) {
        if (link == null) {
            return null;
        }
        if (link.startsWith(DIAGRAM)) {
            final DiagramFiles files = context.diagrams().get(link.substring(DIAGRAM.length()));
            return files == null ? null : files.linkTarget();
        }
        if (link.startsWith(PAGE)) {
            return context.pageLinks().get(link.substring(PAGE.length()));
        }
        return link;
    }

    /**
     * Returns the image to embed for a diagram, following the setting.
     *
     * @param diagramId the diagram
     * @param context   the files of the run and the setting
     * @return the path of the image, {@code null} for a link instead
     */
    public static String image(final String diagramId, final PageContext context) {
        final DiagramFiles files = context.diagrams().get(diagramId);
        return files == null || context.embed() == EmbedMode.LINK ? null : files.image();
    }

    /**
     * Returns the target of a link to a diagram.
     *
     * @param diagramId the diagram
     * @param context   the files of the run
     * @return the target, {@code null} if the diagram has no file
     */
    public static String diagram(final String diagramId, final PageContext context) {
        final DiagramFiles files = context.diagrams().get(diagramId);
        return files == null ? null : files.linkTarget();
    }
}
