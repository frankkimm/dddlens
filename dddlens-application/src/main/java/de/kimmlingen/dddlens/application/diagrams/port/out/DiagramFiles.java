package de.kimmlingen.dddlens.application.diagrams.port.out;

/**
 * The files of a diagram of the run, as paths relative to the target folder of the pages, with {@code /}.
 *
 * @param mermaid text of a Mermaid diagram to embed; {@code null} until diagrams exist in that form
 * @param image   the rendered image (SVG); {@code null} if the run rendered none
 * @param html    the page of the diagram in the browser; {@code null} if none
 * @param source  the text form, e.g. PlantUML; {@code null} if none
 */
public record DiagramFiles(String mermaid, String image, String html, String source) {

    /**
     * Returns the target of a link to the diagram: its page, else its image, else its text form.
     *
     * @return the path, {@code null} without any file
     */
    public String linkTarget() {
        return html != null ? html : image != null ? image : source;
    }
}
