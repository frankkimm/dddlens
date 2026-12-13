package de.kimmlingen.dddlens.application.recording.model;

import java.util.List;
import java.util.Objects;

/**
 * Which images and charts belong to an application, so that its deliveries are assigned to it.
 *
 * @param application name of the application
 * @param images      names of images, e.g. {@code example/order}
 * @param charts      paths or names of charts, e.g. {@code charts/order}
 */
public record DeploymentAssignmentCommand(String application, List<String> images, List<String> charts) {

    /**
     * Validates and copies.
     *
     * @param application not blank
     * @param images      {@code null} becomes empty; blank names are left out, the others stripped
     * @param charts      {@code null} becomes empty; blank names are left out, the others stripped
     * @throws IllegalArgumentException for a blank application or neither image nor chart
     */
    public DeploymentAssignmentCommand {
        if (application == null || application.isBlank()) {
            throw new IllegalArgumentException("application must not be blank");
        }
        images = names(images);
        charts = names(charts);
        if (images.isEmpty() && charts.isEmpty()) {
            throw new IllegalArgumentException("an assignment names an image or a chart");
        }
    }

    private static List<String> names(final List<String> names) {
        return names == null ? List.of() : names.stream().filter(Objects::nonNull).map(String::strip)
            .filter(name -> !name.isEmpty()).distinct().toList();
    }
}
