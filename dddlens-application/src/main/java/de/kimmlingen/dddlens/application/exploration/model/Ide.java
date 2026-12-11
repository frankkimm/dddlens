package de.kimmlingen.dddlens.application.exploration.model;

/**
 * A development environment that opens source files at a line.
 */
public enum Ide {

    /** IntelliJ IDEA. */
    INTELLIJ("IntelliJ IDEA"),

    /** Visual Studio Code. */
    VSCODE("VS Code");

    private final String label;

    Ide(final String label) {
        this.label = label;
    }

    /**
     * Returns the name people know it by.
     *
     * @return the name
     */
    public String label() {
        return label;
    }
}
