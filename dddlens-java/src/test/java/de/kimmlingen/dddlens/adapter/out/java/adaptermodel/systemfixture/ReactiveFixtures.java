package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture;

import io.smallrye.reactive.messaging.MutinyEmitter;
import org.eclipse.microprofile.reactive.messaging.Channel;
import org.eclipse.microprofile.reactive.messaging.Emitter;
import org.eclipse.microprofile.reactive.messaging.Incoming;
import org.eclipse.microprofile.reactive.messaging.Outgoing;

/**
 * Senders and receivers of SmallRye Reactive Messaging for the tests of the technology.
 */
public final class ReactiveFixtures {

    private ReactiveFixtures() {
    }

    /**
     * An order placed elsewhere.
     *
     * @param order the order
     */
    public record OrderPlaced(String order) {
    }

    /**
     * A shipment sent.
     *
     * @param shipment the shipment
     */
    public record ShipmentSent(String shipment) {
    }

    /** Receives orders over a connector. */
    public static class OrderReceiver {

        /**
         * Receives an order.
         *
         * @param placed the order
         */
        @Incoming("orders-in")
        public void onOrder(final OrderPlaced placed) {
            // received
        }
    }

    /** Receives prices and sends them on with a price. */
    public static class PriceProcessor {

        /**
         * Prices a product.
         *
         * @param product the product
         * @return the product with a price
         */
        @Incoming("prices")
        @Outgoing("priced")
        public String price(final String product) {
            return product + ":1";
        }
    }

    /** Connects two of its methods over a channel without connector. */
    public static class InternalPipeline {

        /**
         * Produces a tick.
         *
         * @return the tick
         */
        @Outgoing("ticks")
        public String produce() {
            return "tick";
        }

        /**
         * Consumes a tick.
         *
         * @param tick the tick
         */
        @Incoming("ticks")
        public void consume(final String tick) {
            // consumed
        }
    }

    /** Sends shipments through an injected emitter field. */
    public static class ShipmentSender {

        @Channel("shipments")
        private Emitter<ShipmentSent> emitter;

        /**
         * Sends a shipment.
         *
         * @param shipment the shipment
         */
        public void ship(final String shipment) {
            emitter.send(new ShipmentSent(shipment));
        }
    }

    /** Sends audit entries through an emitter given to the constructor. */
    public static class AuditSender {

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
}
