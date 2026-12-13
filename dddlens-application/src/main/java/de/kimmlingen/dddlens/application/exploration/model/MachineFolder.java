package de.kimmlingen.dddlens.application.exploration.model;

import java.nio.file.Path;

/**
 * The central folder of dddlens on this computer as the running process uses it.
 *
 * @param home            the folder
 * @param origin          what named it: {@code property}, {@code environment}, {@code settings} or {@code default}
 * @param cache           the folder of the caches
 * @param cacheBytes      the size of all caches in bytes
 * @param mavenRepository the local Maven repository artifacts are resolved in now
 * @param scripts         the folder of the start scripts, the scripts just written and whether it is on the
 *                        {@code PATH}
 */
public record MachineFolder(Path home, String origin, Path cache, long cacheBytes, Path mavenRepository,
        StartScripts scripts) {
}
