package de.kimmlingen.dddlens.worker.application.model;

/**
 * The state of the outputs the web UI recorded as the pages to publish.
 *
 * @param committed whether a commit came about
 * @param commit    the commit, {@code null} without one
 * @param reason    why there is none, {@code null} with one
 */
public record RecordedState(boolean committed, String commit, String reason) {
}
