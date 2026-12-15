package de.kimmlingen.dddlens.launcher;

import java.nio.file.Path;
import java.util.List;

/**
 * Resolves the runtime class path of a module of dddlens.
 */
public interface Resolution {

    /**
     * Resolves the runtime class path of an artifact, the artifact first.
     *
     * @param coordinate {@code group:artifact:version}
     * @return the jar files
     * @throws LauncherException if a library cannot be resolved; the message names its coordinate and the
     *     repositories asked
     */
    List<Path> resolve(String coordinate) throws LauncherException;

    /**
     * The repositories the resolution takes its files from, for the class path cache: a list remembered from other
     * repositories is resolved anew.
     *
     * @return a description of the local and the bundled repository
     */
    String origin();
}
