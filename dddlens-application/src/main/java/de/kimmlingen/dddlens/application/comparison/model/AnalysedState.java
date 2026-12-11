package de.kimmlingen.dddlens.application.comparison.model;

import java.nio.file.Path;

/**
 * A state of the code of an application, documented in its copy.
 *
 * @param commit full commit
 * @param copy   root of the copy
 * @param output folder of the outputs, with the model export
 * @param reused {@code true} if a former comparison left the outputs
 */
public record AnalysedState(String commit, Path copy, Path output, boolean reused) {
}
