package de.kimmlingen.dddlens.application.recording.port.in;

import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentCommand;
import de.kimmlingen.dddlens.application.recording.model.DeploymentAssignmentResult;

/**
 * Names images and charts of an application in the workspace file where its deliveries could not be assigned to it
 * or fit several applications; the next full run uses them.
 */
public interface AssignDeploymentUseCase {

    /**
     * Saves the assignment.
     *
     * @param command the application with its images and charts
     * @return the images and charts the workspace now names for the application
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#UNKNOWN_REFERENCE} for an unknown
     *         application
     */
    DeploymentAssignmentResult execute(DeploymentAssignmentCommand command);
}
