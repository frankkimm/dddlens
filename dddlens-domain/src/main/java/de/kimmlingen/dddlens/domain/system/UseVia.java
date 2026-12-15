package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * How a participant uses a contract.
 */
public sealed interface UseVia {

    /**
     * Name for exports, e.g. {@code client}.
     *
     * @return the kind of use
     */
    String type();

    /**
     * What uses the contract, e.g. the simple name of the client; empty for a declaration.
     *
     * @return the text to show
     */
    String shown();

    /**
     * A client of the code.
     *
     * @param client the client
     */
    record Client(TypeRef client) implements UseVia {

        /**
         * Validates.
         *
         * @param client not {@code null}
         */
        public Client {
            Objects.requireNonNull(client, "client");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "client";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String shown() {
            return client.simpleName();
        }
    }

    /**
     * A step of a process whose performer reaches a client.
     *
     * @param process the key of the process
     * @param element the identifier of the step
     * @param client  the client the performer reaches
     */
    record ProcessStep(String process, String element, String client) implements UseVia {

        /**
         * Validates.
         *
         * @param process not {@code null}
         * @param element not {@code null}
         * @param client  {@code null} becomes empty
         */
        public ProcessStep {
            Objects.requireNonNull(process, "process");
            Objects.requireNonNull(element, "element");
            client = client == null ? "" : client;
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "processStep";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String shown() {
            return process + " / " + element;
        }
    }

    /**
     * Calls of a frontend.
     *
     * @param frontend the frontend
     */
    record FrontendCall(String frontend) implements UseVia {

        /**
         * Validates.
         *
         * @param frontend not {@code null}
         */
        public FrontendCall {
            Objects.requireNonNull(frontend, "frontend");
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "frontend";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String shown() {
            return frontend;
        }
    }

    /**
     * Only the declaration in the workspace: no client of the code was found.
     */
    record Declaration() implements UseVia {

        /**
         * {@inheritDoc}.
         */
        @Override
        public String type() {
            return "declaration";
        }

        /**
         * {@inheritDoc}.
         */
        @Override
        public String shown() {
            return "";
        }
    }
}
