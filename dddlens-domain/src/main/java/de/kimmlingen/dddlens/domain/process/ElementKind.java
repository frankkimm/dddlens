package de.kimmlingen.dddlens.domain.process;

import java.util.Locale;

/**
 * Kind of an element of a process.
 */
public enum ElementKind {

    /** Task without further kind. */
    TASK,

    /** Task carried out by code. */
    SERVICE_TASK,

    /** Task carried out by a person. */
    USER_TASK,

    /** Task that sends a message. */
    SEND_TASK,

    /** Task that waits for a message. */
    RECEIVE_TASK,

    /** Task that runs a script of the engine. */
    SCRIPT_TASK,

    /** Task that evaluates a decision. */
    BUSINESS_RULE_TASK,

    /** Task carried out outside any system. */
    MANUAL_TASK,

    /** Gateway with one way out. */
    GATEWAY_EXCLUSIVE,

    /** Gateway with all ways out. */
    GATEWAY_PARALLEL,

    /** Gateway with some ways out. */
    GATEWAY_INCLUSIVE,

    /** Gateway waiting for the first of several events. */
    GATEWAY_EVENT_BASED,

    /** Gateway with conditions of its own. */
    GATEWAY_COMPLEX,

    /** Event that starts a process. */
    START_EVENT,

    /** Event in the middle of a process that waits. */
    INTERMEDIATE_CATCH_EVENT,

    /** Event in the middle of a process that throws. */
    INTERMEDIATE_THROW_EVENT,

    /** Event attached to a task. */
    BOUNDARY_EVENT,

    /** Event that ends a path. */
    END_EVENT,

    /** Call of another process. */
    CALL_ACTIVITY,

    /** Part of a process drawn inside it. */
    SUB_PROCESS,

    /** Part of a process started by an event. */
    EVENT_SUB_PROCESS,

    /** Text annotation. */
    ANNOTATION;

    /**
     * Tells whether elements of this kind are work: tasks and calls.
     *
     * @return {@code true} for tasks and call activities
     */
    public boolean work() {
        return name().endsWith("_TASK") || this == TASK || this == CALL_ACTIVITY;
    }

    /**
     * Tells whether elements of this kind are events.
     *
     * @return {@code true} for events
     */
    public boolean event() {
        return name().endsWith("_EVENT");
    }

    /**
     * Name for exports, e.g. {@code service-task}.
     *
     * @return the name in kebab case
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
