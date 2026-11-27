package de.kimmlingen.dddlens.domain.workspace;

/**
 * Settings of the web UI kept in the workspace file; runs from the command line and the goals ignore them.
 *
 * @param recording     {@code true} if full runs from the web UI are recorded as a commit
 * @param quickRun      {@code true} if a correction is followed by a quick run of its application
 * @param commitMessage template of the commit message with {@code {applications}}, {@code {revision}} and
 *                      {@code {workspace}}; {@code null} for the default
 */
public record UiSettings(boolean recording, boolean quickRun, String commitMessage) {

    /** The settings without a section {@code ui}. */
    public static final UiSettings DEFAULT = new UiSettings(true, true, null);

    /**
     * Drops an empty template.
     *
     * @param recording     any
     * @param quickRun      any
     * @param commitMessage blank becomes {@code null}
     */
    public UiSettings {
        commitMessage = commitMessage == null || commitMessage.isBlank() ? null : commitMessage.strip();
    }
}
