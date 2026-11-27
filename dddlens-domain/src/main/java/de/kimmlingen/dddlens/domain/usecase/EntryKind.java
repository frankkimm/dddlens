package de.kimmlingen.dddlens.domain.usecase;

/**
 * Kind of the entry of a use case view.
 */
public enum EntryKind {

    /** A use case interface. */
    USE_CASE,

    /** An application service class, where an application has no use case interfaces, or a named entry point. */
    SERVICE,

    /** An inbound adapter receiving messages from a channel. */
    MESSAGE_RECEIVER
}
