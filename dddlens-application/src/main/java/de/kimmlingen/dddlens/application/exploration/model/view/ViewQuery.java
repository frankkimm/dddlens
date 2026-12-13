package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.Objects;

/**
 * Which view of the open workspace to load.
 */
public sealed interface ViewQuery permits ViewQuery.Status, ViewQuery.System, ViewQuery.Application,
        ViewQuery.Types, ViewQuery.Part, ViewQuery.UseCase, ViewQuery.Type, ViewQuery.Reach, ViewQuery.Interface,
        ViewQuery.Search, ViewQuery.At, ViewQuery.Frontend, ViewQuery.Route, ViewQuery.Operation,
        ViewQuery.Specification, ViewQuery.FrontendElement, ViewQuery.Channels, ViewQuery.ContractChannels,
        ViewQuery.ContractChannel, ViewQuery.Processes, ViewQuery.Process, ViewQuery.ProcessModel,
        ViewQuery.ProcessStep, ViewQuery.Performers, ViewQuery.ProcessMap, DeploymentQuery {

    /**
     * The contract channels of the workspace with their senders and receivers.
     */
    record ContractChannels() implements ViewQuery {
    }

    /**
     * The view of one contract channel.
     *
     * @param channel its key, {@code specification#channel}
     */
    record ContractChannel(String channel) implements ViewQuery {
    }

    /**
     * The view of a component or service of a frontend.
     *
     * @param frontend the name of its frontend
     * @param element  its class name
     */
    record FrontendElement(String frontend, String element) implements ViewQuery {
    }

    /** Whether a workspace is open and how its applications stand. */
    record Status() implements ViewQuery {
    }

    /** The system of all applications. */
    record System() implements ViewQuery {
    }

    /**
     * One application.
     *
     * @param application name
     */
    record Application(String application) implements ViewQuery {

        /**
         * Validates the component.
         *
         * @param application not {@code null}
         */
        public Application {
            Objects.requireNonNull(application, "application");
        }
    }

    /**
     * The types of an application with filters; a filter that is {@code null} or blank lets everything pass.
     *
     * @param application name
     * @param text        part of the simple name
     * @param role        role
     * @param source      kind of source of the role
     * @param layer       layer
     * @param part        part
     * @param withoutRole {@code true} for the types without role only
     */
    record Types(String application, String text, String role, String source, String layer, String part,
            boolean withoutRole) implements ViewQuery {

        /**
         * Validates the component.
         *
         * @param application not {@code null}
         * @param text        filter or {@code null}
         * @param role        filter or {@code null}
         * @param source      filter or {@code null}
         * @param layer       filter or {@code null}
         * @param part        filter or {@code null}
         * @param withoutRole filter
         */
        public Types {
            Objects.requireNonNull(application, "application");
        }
    }

    /**
     * A part of an application.
     *
     * @param application name
     * @param part        name of the part
     */
    record Part(String application, String part) implements ViewQuery {
    }

    /**
     * A use case.
     *
     * @param application name
     * @param entry       qualified name of its entry
     */
    record UseCase(String application, String entry) implements ViewQuery {
    }

    /**
     * A type.
     *
     * @param application name
     * @param type        qualified name
     */
    record Type(String application, String type) implements ViewQuery {
    }

    /**
     * Everything reaching a table, an external system or a channel.
     *
     * @param kind {@link ElementRef.Kind#TABLE}, {@link ElementRef.Kind#EXTERNAL} or {@link ElementRef.Kind#CHANNEL}
     * @param name name of the target
     */
    record Reach(ElementRef.Kind kind, String name) implements ViewQuery {
    }

    /**
     * An offered or used interface.
     *
     * @param application name
     * @param type        qualified name of the interface or client
     */
    record Interface(String application, String type) implements ViewQuery {
    }

    /**
     * A search across all applications.
     *
     * @param query part of a name
     * @param all   {@code true} for all hits of every kind, {@code false} for the first ones per kind
     */
    record Search(String query, boolean all) implements ViewQuery {

        /**
         * Searches for the first hits per kind.
         *
         * @param query part of a name
         */
        public Search(final String query) {
            this(query, false);
        }
    }

    /**
     * A view as it was in a recorded state of the workspace.
     *
     * @param state a commit, or {@code WORKING} for the files in the folder
     * @param query the view
     */
    record At(String state, ViewQuery query) implements ViewQuery {

        /**
         * Validates the components.
         *
         * @param state not {@code null}
         * @param query not {@code null} and not itself in a state
         */
        public At {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(query, "query");
            if (query instanceof At) {
                throw new IllegalArgumentException("a view is in one state");
            }
        }
    }

    /**
     * The view of a frontend.
     *
     * @param frontend its name
     */
    record Frontend(String frontend) implements ViewQuery {
    }

    /**
     * The view of a route.
     *
     * @param frontend the name of its frontend
     * @param route    its path, {@code /} for the empty one
     */
    record Route(String frontend, String route) implements ViewQuery {
    }

    /**
     * The view of an operation of a description of interfaces.
     *
     * @param operation its identifier, {@code specification#operationId} or {@code specification#METHOD path}
     */
    record Operation(String operation) implements ViewQuery {
    }

    /**
     * The view of a description of interfaces.
     *
     * @param specification its name
     */
    record Specification(String specification) implements ViewQuery {
    }

    /**
     * The message channels of an application with their contract channels.
     *
     * @param application the name of the application
     */
    record Channels(String application) implements ViewQuery {
    }

    /**
     * The BPMN processes of an application.
     *
     * @param application the name of the application
     */
    record Processes(String application) implements ViewQuery {
    }

    /**
     * The view of one process.
     *
     * @param application the name of the application
     * @param process     the key of the process, optionally with {@code @number} of a version
     */
    record Process(String application, String process) implements ViewQuery {
    }

    /**
     * The text of a version of a process model.
     *
     * @param application the name of the application
     * @param process     the key of the process, optionally with {@code @number} of a version
     */
    record ProcessModel(String application, String process) implements ViewQuery {
    }

    /**
     * The view of one step of a process.
     *
     * @param application the name of the application
     * @param process     the key of the process
     * @param element     the identifier of the element
     */
    record ProcessStep(String application, String process, String element) implements ViewQuery {
    }

    /**
     * The performers of an application.
     *
     * @param application the name of the application
     */
    record Performers(String application) implements ViewQuery {
    }

    /**
     * The process map of the system.
     */
    record ProcessMap() implements ViewQuery {
    }
}
