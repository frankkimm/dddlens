package de.kimmlingen.dddlens.domain.history;

/**
 * A state in the history of an application.
 *
 * @param revision the commit; {@code null} for the working state that is not committed yet
 * @param project  state of the documented project at that time: its commit or version; {@code null} if unknown
 * @param metrics  key figures; {@code null} if the model export of that state cannot be read
 * @param problem  why the model export cannot be read, e.g. an older format; {@code null} if it can
 */
public record HistoryEntry(Revision revision, String project, Metrics metrics, String problem) {

    /**
     * Checks that an entry has either key figures or a problem.
     *
     * @param revision the commit or {@code null}
     * @param project  the state of the project or {@code null}
     * @param metrics  key figures or {@code null}
     * @param problem  set exactly if there are no key figures
     */
    public HistoryEntry {
        if ((metrics == null) == (problem == null || problem.isBlank())) {
            throw new IllegalArgumentException("an entry has either key figures or a problem");
        }
    }

    /**
     * Tells whether this is the working state.
     *
     * @return {@code true} if it is not committed
     */
    public boolean working() {
        return revision == null;
    }

    /**
     * Tells whether this state can be compared.
     *
     * @return {@code true} if its model export can be read
     */
    public boolean comparable() {
        return metrics != null;
    }
}
