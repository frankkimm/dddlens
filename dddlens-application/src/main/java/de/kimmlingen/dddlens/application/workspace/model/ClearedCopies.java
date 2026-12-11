package de.kimmlingen.dddlens.application.workspace.model;

import java.util.List;

/**
 * Result of listing or removing the copies of states of a workspace.
 *
 * @param copies  every copy found
 * @param removed the copies removed, or with a dry run those that would be
 * @param kept    copies kept because a fixed state points to them
 */
public record ClearedCopies(List<StateCopy> copies, List<StateCopy> removed, List<StateCopy> kept) {
}
