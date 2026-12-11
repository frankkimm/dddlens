package de.kimmlingen.dddlens.application.exploration.model;

/**
 * Settings of dddlens for this computer, for all workspaces, kept apart from every repository.
 *
 * @param graphvizDot path of the Graphviz program {@code dot} that lays out large diagrams; {@code null} to look for
 *                    it on the path and at the usual places
 * @param intellij    path of the program that opens files in IntelliJ IDEA; {@code null} to look for it
 * @param vscode      path of the program that opens files in VS Code; {@code null} to look for it
 */
public record MachineSettings(String graphvizDot, String intellij, String vscode) {

    /** No settings: everything is looked for. */
    public static final MachineSettings NONE = new MachineSettings(null, null, null);

    /**
     * Normalises empty paths to none.
     *
     * @param graphvizDot path or {@code null}
     * @param intellij    path or {@code null}
     * @param vscode      path or {@code null}
     */
    public MachineSettings {
        graphvizDot = blankToNull(graphvizDot);
        intellij = blankToNull(intellij);
        vscode = blankToNull(vscode);
    }

    /**
     * Settings with the Graphviz program only.
     *
     * @param graphvizDot path or {@code null}
     */
    public MachineSettings(final String graphvizDot) {
        this(graphvizDot, null, null);
    }

    /**
     * Returns the path set for the program of a development environment.
     *
     * @param ide the environment
     * @return the path; {@code null} to look for it
     */
    public String program(final Ide ide) {
        return ide == Ide.INTELLIJ ? intellij : vscode;
    }

    /**
     * The same settings with another Graphviz program.
     *
     * @param path path or {@code null}
     * @return the settings
     */
    public MachineSettings withGraphvizDot(final String path) {
        return new MachineSettings(path, intellij, vscode);
    }

    /**
     * The same settings with another program of a development environment.
     *
     * @param ide  the environment
     * @param path path or {@code null}
     * @return the settings
     */
    public MachineSettings withProgram(final Ide ide, final String path) {
        return ide == Ide.INTELLIJ ? new MachineSettings(graphvizDot, path, vscode)
            : new MachineSettings(graphvizDot, intellij, path);
    }

    private static String blankToNull(final String path) {
        return path == null || path.isBlank() ? null : path.strip();
    }
}
