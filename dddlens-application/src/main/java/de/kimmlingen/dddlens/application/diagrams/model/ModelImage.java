package de.kimmlingen.dddlens.application.diagrams.model;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A model that is drawn as it is, e.g. a version of a BPMN process with its own layout.
 *
 * @param id    identifier, e.g. {@code process-order@2}
 * @param path  path of the image below the output directory, e.g. {@code processes/order@2.bpmn.svg}
 * @param title title for the progress
 * @param text  the model
 * @param links target of each element that links somewhere, by the identifier of the element in the model; the
 *              targets are relative to the image
 */
public record ModelImage(String id, String path, String title, String text, Map<String, String> links) {

    /**
     * Validates the components and copies the links.
     *
     * @param id    not {@code null}
     * @param path  not {@code null}
     * @param title {@code null} becomes the identifier
     * @param text  not {@code null}
     * @param links {@code null} becomes empty
     */
    public ModelImage {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(text, "text");
        title = title == null ? id : title;
        links = links == null ? Map.of() : Collections.unmodifiableSortedMap(new TreeMap<>(links));
    }
}
