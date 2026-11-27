package de.kimmlingen.dddlens.domain.wizard;

/**
 * How dddlens gets the types of a project the wizard adds: from a local folder or a fetched repository, built or read
 * as source text.
 */
public enum SourceKind {

    /** Local Maven project, built with Maven, analysed from its classes. */
    MAVEN_BUILD(false, true, Reliability.HIGH),

    /** Local project read as source text, without build. */
    SOURCES(false, false, Reliability.MEDIUM),

    /** Local project whose classes are already built; nothing runs. */
    ARTIFACTS(false, false, Reliability.HIGH),

    /** Local project built with a command of the user. */
    CUSTOM_BUILD(false, true, Reliability.HIGH),

    /** Repository fetched at a state and read as source text. */
    FETCH_SOURCES(true, false, Reliability.MEDIUM),

    /** Repository fetched at a state and built with Maven. */
    FETCH_BUILD(true, true, Reliability.HIGH);

    private final boolean remote;
    private final boolean builds;
    private final Reliability reliability;

    SourceKind(final boolean remote, final boolean builds, final Reliability reliability) {
        this.remote = remote;
        this.builds = builds;
        this.reliability = reliability;
    }

    /**
     * Tells whether the project comes from a Git repository dddlens fetches.
     *
     * @return {@code true} for a repository, {@code false} for a local folder
     */
    public boolean remote() {
        return remote;
    }

    /**
     * Tells whether a build command runs before the analysis.
     *
     * @return {@code true} if the project is built
     */
    public boolean builds() {
        return builds;
    }

    /**
     * Returns how reliable the model of this way is.
     *
     * @return high from classes, medium from source text
     */
    public Reliability reliability() {
        return reliability;
    }

    /**
     * Returns the value of {@code source} in the workspace file.
     *
     * @return {@code sources} for source text, {@code classes} otherwise
     */
    public String source() {
        return reliability == Reliability.MEDIUM ? "sources" : "classes";
    }
}
