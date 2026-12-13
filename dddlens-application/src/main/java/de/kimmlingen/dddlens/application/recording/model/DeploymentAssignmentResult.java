package de.kimmlingen.dddlens.application.recording.model;

import java.util.List;

/**
 * The images and charts the workspace file names for an application after a change.
 *
 * @param application name of the application
 * @param images      the images it names
 * @param charts      the charts it names
 */
public record DeploymentAssignmentResult(String application, List<String> images, List<String> charts) {

    /**
     * Copies the lists.
     *
     * @param application the application
     * @param images      {@code null} becomes empty
     * @param charts      {@code null} becomes empty
     */
    public DeploymentAssignmentResult {
        images = images == null ? List.of() : List.copyOf(images);
        charts = charts == null ? List.of() : List.copyOf(charts);
    }
}
