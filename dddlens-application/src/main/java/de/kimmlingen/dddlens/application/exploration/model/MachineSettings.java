package de.kimmlingen.dddlens.application.exploration.model;

/**
 * Settings of dddlens for this computer, for all workspaces, kept apart from every repository.
 *
 * @param graphvizDot     path of the Graphviz program {@code dot} that lays out large diagrams; {@code null} to look
 *                        for it on the path and at the usual places
 * @param intellij        path of the program that opens files in IntelliJ IDEA; {@code null} to look for it
 * @param vscode          path of the program that opens files in VS Code; {@code null} to look for it
 * @param mavenRepository local Maven repository the artifacts are resolved in; {@code null} for the one of Maven
 *                        ({@code ~/.m2/repository} or the settings of Maven)
 * @param home            central folder of dddlens for start scripts, caches and logs from the next start on;
 *                        {@code null} for {@code ~/.dddlens}, unless the environment names another one
 */
public record MachineSettings(String graphvizDot, String intellij, String vscode, String mavenRepository,
        String home) {

    /** No settings: everything is looked for. */
    public static final MachineSettings NONE = new MachineSettings(null, null, null, null, null);

    /**
     * Normalises empty paths to none.
     *
     * @param graphvizDot     path or {@code null}
     * @param intellij        path or {@code null}
     * @param vscode          path or {@code null}
     * @param mavenRepository path or {@code null}
     * @param home            path or {@code null}
     */
    public MachineSettings {
        graphvizDot = blankToNull(graphvizDot);
        intellij = blankToNull(intellij);
        vscode = blankToNull(vscode);
        mavenRepository = blankToNull(mavenRepository);
        home = blankToNull(home);
    }

    /**
     * Settings with the programs only.
     *
     * @param graphvizDot path or {@code null}
     * @param intellij    path or {@code null}
     * @param vscode      path or {@code null}
     */
    public MachineSettings(final String graphvizDot, final String intellij, final String vscode) {
        this(graphvizDot, intellij, vscode, null, null);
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
        return new MachineSettings(path, intellij, vscode, mavenRepository, home);
    }

    /**
     * The same settings with another program of a development environment.
     *
     * @param ide  the environment
     * @param path path or {@code null}
     * @return the settings
     */
    public MachineSettings withProgram(final Ide ide, final String path) {
        return ide == Ide.INTELLIJ ? new MachineSettings(graphvizDot, path, vscode, mavenRepository, home)
            : new MachineSettings(graphvizDot, intellij, path, mavenRepository, home);
    }

    /**
     * The same settings with another local Maven repository.
     *
     * @param path path or {@code null}
     * @return the settings
     */
    public MachineSettings withMavenRepository(final String path) {
        return new MachineSettings(graphvizDot, intellij, vscode, path, home);
    }

    /**
     * The same settings with another central folder.
     *
     * @param path path or {@code null}
     * @return the settings
     */
    public MachineSettings withHome(final String path) {
        return new MachineSettings(graphvizDot, intellij, vscode, mavenRepository, path);
    }

    private static String blankToNull(final String path) {
        return path == null || path.isBlank() ? null : path.strip();
    }
}
