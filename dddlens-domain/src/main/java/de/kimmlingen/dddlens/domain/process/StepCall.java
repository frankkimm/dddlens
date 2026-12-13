package de.kimmlingen.dddlens.domain.process;

import java.util.Comparator;

/**
 * Another participant of the system a step of a process reaches: the code performing the step calls an interface it
 * offers, through a client of an outbound adapter, or sends on a channel it receives from.
 *
 * @param process     key of the process in the application holding it
 * @param element     identifier of the step in the model
 * @param participant name of the reached application or external system
 * @param application whether the participant is an application of the workspace, with a page of its own
 * @param target      qualified name of the offered interface, or the name of the channel; empty if not known
 * @param client      qualified name of the client the performer reaches it with; empty for a channel
 * @param channel     whether the step reaches the participant over a channel instead of an interface
 * @param caller      the application whose code performs the step and holds the client
 */
public record StepCall(String process, String element, String participant, boolean application, String target,
        String client, boolean channel, String caller) implements Comparable<StepCall> {

    private static final Comparator<StepCall> ORDER = Comparator.comparing(StepCall::process)
        .thenComparing(StepCall::element).thenComparing(StepCall::participant).thenComparing(StepCall::target)
        .thenComparing(StepCall::client).thenComparing(StepCall::caller);

    /**
     * Validates the components; missing texts become empty.
     *
     * @param process     not blank
     * @param element     not blank
     * @param participant not blank
     * @param application whether an application of the workspace
     * @param target      {@code null} becomes empty
     * @param client      {@code null} becomes empty
     * @param channel     whether over a channel
     * @param caller      not blank
     */
    public StepCall {
        if (process == null || process.isBlank() || element == null || element.isBlank() || participant == null
            || participant.isBlank() || caller == null || caller.isBlank()) {
            throw new IllegalArgumentException("a call of a step needs process, element, participant and caller");
        }
        target = target == null ? "" : target;
        client = client == null ? "" : client;
    }

    /**
     * The interface or channel for people: the simple name of an interface, the name of a channel.
     *
     * @return the name, empty if not known
     */
    public String targetName() {
        return channel ? target : target.substring(target.lastIndexOf('.') + 1);
    }

    /**
     * What the step calls for people, e.g. {@code inventory (StockApi)}.
     *
     * @return the participant with interface or channel in brackets, if known
     */
    public String label() {
        return target.isEmpty() ? participant : participant + " (" + targetName() + ")";
    }

    @Override
    public int compareTo(final StepCall other) {
        return ORDER.compare(this, other);
    }
}
