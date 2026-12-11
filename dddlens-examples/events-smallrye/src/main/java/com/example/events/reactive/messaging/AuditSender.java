package com.example.events.reactive.messaging;

import io.smallrye.reactive.messaging.MutinyEmitter;
import org.eclipse.microprofile.reactive.messaging.Channel;

/**
 * Records audit entries through an emitter given to the constructor.
 */
public class AuditSender {

    private final MutinyEmitter<String> audit;

    /**
     * Creates the sender.
     *
     * @param audit the emitter
     */
    public AuditSender(@Channel("audit") final MutinyEmitter<String> audit) {
        this.audit = audit;
    }

    /**
     * Records an entry.
     *
     * @param entry the entry
     */
    public void record(final String entry) {
        audit.sendAndAwait(entry);
    }
}
