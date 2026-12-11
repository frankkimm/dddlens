package org.eclipse.microprofile.reactive.messaging;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Stand-in for the annotation of MicroProfile Reactive Messaging in the tests: only its name and value are read. */
@Retention(RetentionPolicy.RUNTIME)
public @interface Incoming {

    /**
     * The logical name of the channel.
     *
     * @return the name
     */
    String value();
}
