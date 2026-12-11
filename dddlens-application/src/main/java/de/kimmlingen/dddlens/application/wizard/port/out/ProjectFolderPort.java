package de.kimmlingen.dddlens.application.wizard.port.out;

import java.nio.file.Path;
import java.util.List;

/**
 * Looks at a folder the wizard is given, without changing anything in it.
 */
public interface ProjectFolderPort {

    /** Places of an existing configuration in a project, in the order they are proposed. */
    List<String> CONFIG_FILES = List.of("dddlens.yaml", "dddlens/dddlens.yaml",
        "src/dddlens/dddlens.yaml");

    /**
     * Looks at a folder.
     *
     * @param directory the folder
     * @return what it is
     */
    Folder inspect(Path directory);

    /**
     * Tells whether a folder holds compiled classes, e.g. the output folder of a module.
     *
     * @param directory the folder
     * @return {@code true} if it holds at least one {@code .class} file
     */
    boolean hasClasses(Path directory);

    /**
     * A folder.
     *
     * @param exists     it exists and is a folder
     * @param readable   it can be read
     * @param writable   files can be created in it
     * @param maven      a {@code pom.xml} lies at its root
     * @param gradle     a Gradle build or settings script lies at its root
     * @param configFile the first of {@link #CONFIG_FILES} that exists, relative to the folder; {@code null} if none
     */
    record Folder(boolean exists, boolean readable, boolean writable, boolean maven, boolean gradle,
            String configFile) {
    }
}
