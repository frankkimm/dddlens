package de.kimmlingen.dddlens.domain.usecase;

import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * What happens at the rims of an application, per method, read from the code of its adapters: which inbound adapter
 * calls which use case through which operations, what an outbound adapter does for a method of a port, and what a
 * message receiver calls.
 *
 * @param callers   inbound adapters calling use cases
 * @param portSteps work of the outbound adapters per method of a port
 * @param receivers inbound adapters receiving messages
 */
public record RimFacts(List<Caller> callers, List<PortStep> portSteps, List<Receiver> receivers) {

    /**
     * Copies the lists.
     *
     * @param callers   callers or {@code null}
     * @param portSteps steps or {@code null}
     * @param receivers receivers or {@code null}
     */
    public RimFacts {
        callers = callers == null ? List.of() : List.copyOf(callers);
        portSteps = portSteps == null ? List.of() : List.copyOf(portSteps);
        receivers = receivers == null ? List.of() : List.copyOf(receivers);
    }

    /**
     * Returns facts without any rim: no adapters known.
     *
     * @return the empty facts
     */
    public static RimFacts empty() {
        return new RimFacts(null, null, null);
    }

    /**
     * Returns the work of the outbound adapters for a method of a port.
     *
     * @param port   the port
     * @param method name of the method
     * @return the steps, one per implementing adapter
     */
    public List<PortStep> steps(final TypeRef port, final String method) {
        return portSteps.stream().filter(step -> step.port().equals(port) && step.method().equals(method)).toList();
    }

    /**
     * Tells whether outbound adapters are known for a port.
     *
     * @param port the port
     * @return {@code true} if at least one adapter implements it
     */
    public boolean hasAdapter(final TypeRef port) {
        return portSteps.stream().anyMatch(step -> step.port().equals(port));
    }

    /**
     * An inbound adapter calling a use case.
     *
     * @param adapter    the inbound adapter, e.g. a controller
     * @param useCase    the called use case or service
     * @param operations operations of the adapter that call it; empty if not determinable
     */
    public record Caller(TypeRef adapter, TypeRef useCase, List<String> operations) {

        /**
         * Validates the components and sorts the operations.
         *
         * @param adapter    adapter; required
         * @param useCase    use case; required
         * @param operations operations or {@code null}
         */
        public Caller {
            Objects.requireNonNull(adapter, "adapter");
            Objects.requireNonNull(useCase, "useCase");
            operations = operations == null ? List.of() : operations.stream().sorted().distinct().toList();
        }
    }

    /**
     * What an outbound adapter does for one method of a port it implements.
     *
     * @param port        the port
     * @param method      name of the method
     * @param adapter     the implementing adapter
     * @param persistence repositories of a persistence technology the adapter method calls
     * @param endpoints   tables, database, external systems and channels the adapter method reaches
     * @param calls       what the calls of other systems do, by their HTTP methods: {@link AccessKind#WRITE} if one
     *                    writes, {@link AccessKind#READ} if all known read, {@link AccessKind#UNKNOWN} without any
     */
    public record PortStep(TypeRef port, String method, TypeRef adapter, List<TypeRef> persistence,
            List<Endpoint> endpoints, AccessKind calls) {

        /**
         * Validates the components and copies the lists.
         *
         * @param port        port; required
         * @param method      method; required
         * @param adapter     adapter; required
         * @param persistence repositories or {@code null}
         * @param endpoints   endpoints or {@code null}
         * @param calls       access of the calls of other systems; {@code null} becomes unknown
         */
        public PortStep {
            Objects.requireNonNull(port, "port");
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(adapter, "adapter");
            persistence = persistence == null ? List.of() : List.copyOf(persistence);
            endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
            calls = calls == null ? AccessKind.UNKNOWN : calls;
        }

        /**
         * Creates a step without known calls of other systems.
         *
         * @param port        port; required
         * @param method      method; required
         * @param adapter     adapter; required
         * @param persistence repositories or {@code null}
         * @param endpoints   endpoints or {@code null}
         */
        public PortStep(final TypeRef port, final String method, final TypeRef adapter,
                final List<TypeRef> persistence, final List<Endpoint> endpoints) {
            this(port, method, adapter, persistence, endpoints, AccessKind.UNKNOWN);
        }
    }

    /**
     * An inbound adapter receiving messages and what it calls then.
     *
     * @param adapter the receiving adapter
     * @param channel name of the channel; {@code null} if not determinable
     * @param calls   calls of the receiving method
     */
    public record Receiver(TypeRef adapter, String channel, List<CallSite> calls) {

        /**
         * Validates the components and copies the calls.
         *
         * @param adapter adapter; required
         * @param channel channel or {@code null}
         * @param calls   calls or {@code null}
         */
        public Receiver {
            Objects.requireNonNull(adapter, "adapter");
            calls = calls == null ? List.of() : List.copyOf(calls);
        }
    }
}
