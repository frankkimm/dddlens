package de.kimmlingen.dddlens.launcher;

/**
 * What the launcher starts: the web UI or the command line, each from the libraries of one module of dddlens.
 */
public enum Mode {

    /** The web UI, started with the subcommand {@code ui}. */
    UI("ui", "dddlens-ui", "de.kimmlingen.dddlens.adapter.in.web.UiMain"),

    /** The command line: its subcommands and options. */
    CLI("cli", "dddlens-cli", "de.kimmlingen.dddlens.adapter.in.cli.DddlensCommand");

    private final String key;

    private final String artifactId;

    private final String mainClass;

    Mode(final String key, final String artifactId, final String mainClass) {
        this.key = key;
        this.artifactId = artifactId;
        this.mainClass = mainClass;
    }

    /**
     * The mode a first argument selects: {@code ui} the web UI, anything else the command line, whose parser
     * reports an unknown command.
     *
     * @param first the first argument
     * @return the mode
     */
    public static Mode of(final String first) {
        return UI.key.equals(first) ? UI : CLI;
    }

    /**
     * Name of the mode in the files of the class path cache.
     *
     * @return {@code ui} or {@code cli}
     */
    public String key() {
        return key;
    }

    /**
     * The module whose runtime libraries the mode needs.
     *
     * @return the artifact id in the group of dddlens
     */
    public String artifactId() {
        return artifactId;
    }

    /**
     * The class whose {@code main} starts the mode.
     *
     * @return the fully qualified name
     */
    public String mainClass() {
        return mainClass;
    }
}
