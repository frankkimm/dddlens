package de.kimmlingen.dddlens.domain.process;

import java.util.List;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * An element of a process: a task, gateway, event, call or part of the process.
 *
 * @param id              identifier, unique in the process
 * @param name            name for people, or {@code null}
 * @param kind            kind
 * @param eventDefinition what an event waits for or throws; {@link EventDefinition#NONE} for other elements
 * @param parent          identifier of the part of the process it lies in, or {@code null}
 * @param attachedTo      identifier of the task a boundary event is attached to, or {@code null}
 * @param work            the work the element hands to code; {@link Work#NONE} if none
 * @param timer           time an event waits for, or {@code null}
 * @param calledProcess   identifier of the process a call activity starts, a text or an expression, or {@code null}
 * @param decision        identifier of the decision a business rule task evaluates, or {@code null}
 * @param message         identifier of the message of an event or task, or {@code null}
 * @param error           identifier of the error of an event, or {@code null}
 * @param reads           names of the variables the element reads, sorted
 * @param writes          names of the variables the element writes, sorted
 */
public record ProcessElement(String id, String name, ElementKind kind, EventDefinition eventDefinition, String parent,
        String attachedTo, Work work, Timer timer, String calledProcess, String decision, String message,
        String error, java.util.Set<String> reads, java.util.Set<String> writes) {

    /**
     * Validates the components.
     *
     * @param id              identifier; not blank
     * @param name            name; blank becomes {@code null}
     * @param kind            kind; not {@code null}
     * @param eventDefinition definition; {@code null} becomes {@link EventDefinition#NONE}
     * @param parent          parent; blank becomes {@code null}
     * @param attachedTo      task of a boundary event; blank becomes {@code null}
     * @param work            work; {@code null} becomes {@link Work#NONE}
     * @param timer           timer or {@code null}
     * @param calledProcess   called process; blank becomes {@code null}
     * @param decision        decision; blank becomes {@code null}
     * @param message         message; blank becomes {@code null}
     * @param error           error; blank becomes {@code null}
     * @param reads           read variables; {@code null} becomes empty
     * @param writes          written variables; {@code null} becomes empty
     */
    public ProcessElement {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("an element of a process needs an identifier");
        }
        if (kind == null) {
            throw new IllegalArgumentException("element " + id + " needs a kind");
        }
        name = Work.label(name);
        eventDefinition = eventDefinition == null ? EventDefinition.NONE : eventDefinition;
        parent = Work.blankToNull(parent);
        attachedTo = Work.blankToNull(attachedTo);
        work = work == null ? Work.NONE : work;
        calledProcess = Work.blankToNull(calledProcess);
        decision = Work.blankToNull(decision);
        message = Work.blankToNull(message);
        error = Work.blankToNull(error);
        reads = java.util.Collections.unmodifiableSortedSet(new TreeSet<>(reads == null ? List.of() : reads));
        writes = java.util.Collections.unmodifiableSortedSet(new TreeSet<>(writes == null ? List.of() : writes));
    }

    /**
     * Creates an element with only identifier, name and kind.
     *
     * @param id   identifier
     * @param name name or {@code null}
     * @param kind kind
     * @return the element
     */
    public static ProcessElement of(final String id, final String name, final ElementKind kind) {
        return new ProcessElement(id, name, kind, null, null, null, null, null, null, null, null, null, null, null);
    }

    /**
     * Returns the name for people: the name or, without one, the identifier.
     *
     * @return the label
     */
    public String label() {
        return name == null ? id : name;
    }

    /**
     * Returns this element with its work.
     *
     * @param newWork the work
     * @return the element
     */
    public ProcessElement withWork(final Work newWork) {
        return new ProcessElement(id, name, kind, eventDefinition, parent, attachedTo, newWork, timer, calledProcess,
            decision, message, error, reads, writes);
    }

    /**
     * Returns this element with further information of an engine.
     *
     * @param newCalledProcess called process or {@code null} to keep the current one
     * @param newDecision      decision or {@code null} to keep the current one
     * @param newReads         further read variables
     * @param newWrites        further written variables
     * @return the element
     */
    public ProcessElement withDetails(final String newCalledProcess, final String newDecision,
            final java.util.Collection<String> newReads, final java.util.Collection<String> newWrites) {
        final SortedSet<String> allReads = new TreeSet<>(reads);
        allReads.addAll(newReads);
        final SortedSet<String> allWrites = new TreeSet<>(writes);
        allWrites.addAll(newWrites);
        return new ProcessElement(id, name, kind, eventDefinition, parent, attachedTo, work, timer,
            newCalledProcess == null ? calledProcess : newCalledProcess, newDecision == null ? decision : newDecision,
            message, error, allReads, allWrites);
    }
}
