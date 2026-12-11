package de.kimmlingen.dddlens.application.workspace.model;

import java.util.function.Supplier;

/**
 * Receiver of the progress of a piece of work that goes through a known number of items, such as the classes read or
 * the images rendered. The work reaches the receiver of the step it belongs to through {@link #current()}, so that
 * the ports in between need not carry it.
 */
@FunctionalInterface
public interface WorkProgress {

    /** Receiver that ignores everything. */
    WorkProgress NONE = (done, total, item) -> {
    };

    /** The receiver of the work running in this thread. */
    ScopedValue<WorkProgress> CURRENT = ScopedValue.newInstance();

    /**
     * Tells how far the work is.
     *
     * @param done  number of items done
     * @param total number of all items, at least {@code done}
     * @param item  the item being worked on now; {@code null} when done or unknown
     */
    void worked(int done, int total, String item);

    /**
     * Returns the receiver of the work running in this thread.
     *
     * @return the receiver; {@link #NONE} if nobody listens
     */
    static WorkProgress current() {
        return CURRENT.orElse(NONE);
    }

    /**
     * Tells whether somebody listens to the work running in this thread, so that the work may report item by item.
     *
     * @return {@code true} if a receiver is bound
     */
    static boolean listened() {
        return CURRENT.isBound() && CURRENT.get() != NONE;
    }

    /**
     * Runs work with a receiver of its progress.
     *
     * @param progress the receiver
     * @param work     the work
     * @param <T>      type of the result
     * @return the result of the work
     */
    static <T> T with(final WorkProgress progress, final Supplier<T> work) {
        return ScopedValue.where(CURRENT, progress).call(work::get);
    }
}
