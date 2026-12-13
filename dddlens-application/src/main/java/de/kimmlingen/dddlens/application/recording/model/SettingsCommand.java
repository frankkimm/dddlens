package de.kimmlingen.dddlens.application.recording.model;

/**
 * New settings of the web UI for the workspace file.
 *
 * @param recording     record full runs as a commit
 * @param quickRun      run quickly after a correction
 * @param commitMessage template of the commit message; empty for the default
 * @param fingerprint   fingerprint of the workspace file the user saw
 * @param checkouts     folder for copies of states and fetched repositories, relative to the workspace file or
 *                      absolute; empty for the default; {@code null} leaves it as it is
 * @param graphvizDot   path of the Graphviz program for this computer; empty to look for it; {@code null} leaves it
 * @param intellij      path of the program of IntelliJ IDEA for this computer; empty to look for it; {@code null}
 *                      leaves it
 * @param vscode        path of the program of VS Code for this computer; empty to look for it; {@code null} leaves it
 * @param buildDependencies whether runs fetch missing dependencies of charts; {@code null} leaves it as it is
 */
public record SettingsCommand(boolean recording, boolean quickRun, String commitMessage, String fingerprint,
        String checkouts, String graphvizDot, String intellij, String vscode, Boolean buildDependencies) {

    /**
     * Creates new settings that leave fetching the dependencies of charts as it is.
     *
     * @param recording     record full runs as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message; empty for the default
     * @param fingerprint   fingerprint of the workspace file the user saw
     * @param checkouts     folder for copies, empty for the default, {@code null} to leave it
     * @param graphvizDot   path of dot, empty to look for it, {@code null} to leave it
     * @param intellij      path of IntelliJ IDEA, empty to look for it, {@code null} to leave it
     * @param vscode        path of VS Code, empty to look for it, {@code null} to leave it
     */
    public SettingsCommand(final boolean recording, final boolean quickRun, final String commitMessage,
            final String fingerprint, final String checkouts, final String graphvizDot, final String intellij,
            final String vscode) {
        this(recording, quickRun, commitMessage, fingerprint, checkouts, graphvizDot, intellij, vscode, null);
    }

    /**
     * Creates new settings that leave the programs of the development environments as they are.
     *
     * @param recording     record full runs as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message; empty for the default
     * @param fingerprint   fingerprint of the workspace file the user saw
     * @param checkouts     folder for copies, empty for the default, {@code null} to leave it
     * @param graphvizDot   path of dot, empty to look for it, {@code null} to leave it
     */
    public SettingsCommand(final boolean recording, final boolean quickRun, final String commitMessage,
            final String fingerprint, final String checkouts, final String graphvizDot) {
        this(recording, quickRun, commitMessage, fingerprint, checkouts, graphvizDot, null, null);
    }

    /**
     * Creates new settings that leave the program dot as it is.
     *
     * @param recording     record full runs as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message; empty for the default
     * @param fingerprint   fingerprint of the workspace file the user saw
     * @param checkouts     folder for copies, empty for the default, {@code null} to leave it
     */
    public SettingsCommand(final boolean recording, final boolean quickRun, final String commitMessage,
            final String fingerprint, final String checkouts) {
        this(recording, quickRun, commitMessage, fingerprint, checkouts, null);
    }

    /**
     * Creates new settings that leave the folder for copies as it is.
     *
     * @param recording     record full runs as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message; empty for the default
     * @param fingerprint   fingerprint of the workspace file the user saw
     */
    public SettingsCommand(final boolean recording, final boolean quickRun, final String commitMessage,
            final String fingerprint) {
        this(recording, quickRun, commitMessage, fingerprint, null, null);
    }
}
