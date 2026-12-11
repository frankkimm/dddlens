package com.example.events.artemis.messaging;

/**
 * How the broker hands on the messages of an address.
 */
public enum Routing {

    /** To one receiver of the address. */
    ANYCAST,

    /** To every subscription of the address. */
    MULTICAST
}
