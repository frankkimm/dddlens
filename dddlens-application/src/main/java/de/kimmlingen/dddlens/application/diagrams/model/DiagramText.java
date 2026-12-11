package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Objects;

/**
 * Written texts of one diagram, the input of its images and of its entry on the diagram page.
 *
 * @param id       identifier, the base file name
 * @param title    title of the diagram
 * @param section  heading of the section of the diagram page the diagram belongs to
 * @param folder   folder below the output directory, empty for none
 * @param nomnoml  nomnoml text, empty for none (e.g. sequence diagrams)
 * @param plantUml PlantUML text, empty for none
 */
public record DiagramText(String id, String title, String section, String folder, String nomnoml, String plantUml) {

    /**
     * Validates the components.
     *
     * @param id       identifier; must not be {@code null}
     * @param title    title; {@code null} becomes the identifier
     * @param section  section; {@code null} becomes empty
     * @param folder   folder; {@code null} becomes empty
     * @param nomnoml  nomnoml text; {@code null} becomes empty
     * @param plantUml PlantUML text; {@code null} becomes empty
     */
    public DiagramText {
        Objects.requireNonNull(id, "id");
        title = title == null ? id : title;
        section = section == null ? "" : section;
        folder = folder == null ? "" : folder;
        nomnoml = nomnoml == null ? "" : nomnoml;
        plantUml = plantUml == null ? "" : plantUml;
    }

    /**
     * Returns the path of a file of the diagram below the output directory.
     *
     * @param suffix suffix including the dot, e.g. {@code .puml}
     * @return the path
     */
    public String path(final String suffix) {
        return (folder.isEmpty() ? "" : folder + "/") + id + suffix;
    }
}
