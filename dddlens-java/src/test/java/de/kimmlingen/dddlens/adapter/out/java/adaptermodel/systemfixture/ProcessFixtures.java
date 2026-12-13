package de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture;

import io.camunda.client.CamundaClient;
import io.camunda.client.annotation.Deployment;
import io.camunda.client.annotation.JobWorker;
import java.util.List;
import java.util.Map;

/**
 * Code that works with processes of an engine, for the tests of the technologies.
 */
public final class ProcessFixtures {

    /** Job type as constant. */
    public static final String SHIP = "order.ship";

    private ProcessFixtures() {
    }

    /**
     * Workers by annotation.
     */
    @Deployment(resources = "classpath*:/processes/**/*.bpmn")
    public static class AnnotatedWorkers {

        /** Ships. */
        @JobWorker(type = SHIP)
        public void ship() {
            // performs the step
        }

        /** Bills; the job type is the name of the method. */
        @JobWorker
        public void bill() {
            // performs the step
        }

        /** Packs; the job type comes from the configuration. */
        @JobWorker(type = "${orders.pack-type}")
        public void pack() {
            // performs the step
        }
    }

    /**
     * A step a registration loops over.
     */
    public interface StepUseCase {

        /**
         * The job type.
         *
         * @return the type
         */
        String handledJobType();
    }

    /**
     * Reserves.
     */
    public static class ReserveUseCase implements StepUseCase {

        @Override
        public String handledJobType() {
            return "order.reserve";
        }
    }

    /**
     * Cancels.
     */
    public static class CancelUseCase implements StepUseCase {

        @Override
        public String handledJobType() {
            return "order.cancel";
        }
    }

    /**
     * Registers the steps with the client.
     */
    public static class Receiver {

        private final CamundaClient client;

        private final List<StepUseCase> useCases;

        /**
         * Creates the receiver.
         *
         * @param client   the client
         * @param useCases the steps
         */
        public Receiver(final CamundaClient client, final List<StepUseCase> useCases) {
            this.client = client;
            this.useCases = useCases;
        }

        /** Registers all steps. */
        public void register() {
            for (final StepUseCase useCase : useCases) {
                client.newWorker().jobType(useCase.handledJobType()).handler(useCase).send();
            }
        }

        /** Registers the listeners of the tasks of people. */
        public void listeners() {
            listen("order.task-created");
            listen("order.task-completed");
        }

        private void listen(final String type) {
            client.newWorker().jobType(type).send();
        }

        /**
         * Registers a step known only at run time.
         *
         * @param type the type
         */
        public void dynamic(final String type) {
            client.newWorker().jobType(type).send();
        }
    }

    /**
     * Why a step fails.
     *
     * @param code    error code
     * @param message text
     */
    public record Failure(String code, String message) {
    }

    /**
     * Deploys, starts, sends messages and throws errors.
     */
    public static class Starter {

        private final CamundaClient client;

        /**
         * Creates the starter.
         *
         * @param client the client
         */
        public Starter(final CamundaClient client) {
            this.client = client;
        }

        /** Deploys the model. */
        public void deploy() {
            client.newDeployResourceCommand().addResourceFromClasspath("processes/order.bpmn").send();
        }

        /**
         * Starts a process with a variable.
         *
         * @param id the order
         */
        public void start(final String id) {
            client.newCreateInstanceCommand().bpmnProcessId("order-fulfilment").variables(Map.of("orderId", id))
                .send();
        }

        /** Tells that an order was paid. */
        public void paid() {
            client.newPublishMessageCommand().messageName("order.paid").send();
        }

        /** Fails a shipment. */
        public void fail() {
            client.newThrowErrorCommand(1L).errorCode("SHIPPING_FAILED").send();
        }

        /** Fails for want of stock; the code comes from the component of a record. */
        public void missing() {
            reject(new Failure("STOCK_MISSING", "no stock"));
        }

        private void reject(final Failure failure) {
            client.newThrowErrorCommand(2L).errorCode(failure.code()).send();
        }
    }
}
