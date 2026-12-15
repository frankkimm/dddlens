package de.kimmlingen.dddlens.application.exploration.model.view;

import java.util.Objects;

/**
 * Reference to an element shown in a view of the web UI; the target of every click. Types and use cases are named by
 * their qualified name, the other elements by their name in the model.
 *
 * @param kind        kind of element
 * @param application application it belongs to; {@code null} for elements of the system
 * @param id          stable identifier within the application
 * @param label       short text to show
 */
public record ElementRef(Kind kind, String application, String id, String label) {

    /**
     * Validates the components.
     *
     * @param kind        not {@code null}
     * @param application application or {@code null}
     * @param id          not {@code null}
     * @param label       label; {@code null} becomes the simple form of the identifier
     */
    public ElementRef {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(id, "id");
        label = label == null ? simple(id) : label;
    }

    /**
     * Creates the reference to a type.
     *
     * @param application application
     * @param type        qualified name
     * @return the reference
     */
    public static ElementRef type(final String application, final String type) {
        return new ElementRef(Kind.TYPE, application, type, simple(type));
    }

    /**
     * Creates the reference to a use case by its entry.
     *
     * @param application application
     * @param entry       qualified name of the entry
     * @return the reference
     */
    public static ElementRef useCase(final String application, final String entry) {
        return new ElementRef(Kind.USE_CASE, application, entry, useCaseLabel(entry));
    }

    /** Start of the identifier of an endpoint of an offered interface, to tell it from an operation of a specification. */
    public static final String ENDPOINT = "endpoint:";

    /**
     * Creates the reference to an endpoint of an offered interface: an operation whose page is the interface with the
     * operation marked. The identifier is {@code endpoint:<interface> <METHOD> <path>}.
     *
     * @param application application offering the interface
     * @param type        qualified name of the interface
     * @param method      HTTP method
     * @param path        HTTP path
     * @return the reference, labelled {@code METHOD /path}
     */
    public static ElementRef endpoint(final String application, final String type, final String method,
            final String path) {
        return new ElementRef(Kind.OPERATION, application, ENDPOINT + type + " " + method + " " + path,
            method + " " + path);
    }

    /**
     * Creates the reference to an application.
     *
     * @param name name of the application
     * @return the reference
     */
    public static ElementRef application(final String name) {
        return new ElementRef(Kind.APPLICATION, name, name, name);
    }

    /**
     * Returns the simple name of a qualified name, nested types with a dot.
     *
     * @param qualified qualified name
     * @return the part after the last package dot
     */
    public static String simple(final String qualified) {
        final String nested = qualified.replace('$', '.');
        int index = nested.length();
        for (int dot = nested.lastIndexOf('.'); dot >= 0; dot = nested.lastIndexOf('.', dot - 1)) {
            if (dot + 1 < nested.length() && Character.isUpperCase(nested.charAt(dot + 1))) {
                index = dot;
            } else {
                break;
            }
        }
        return index == nested.length() ? nested.substring(nested.lastIndexOf('.') + 1) : nested.substring(index + 1);
    }

    /**
     * Returns the name of a use case as people call it: the simple name of its entry without the suffix
     * {@code UseCase}.
     *
     * @param entry qualified name of the entry
     * @return the name
     */
    public static String useCaseLabel(final String entry) {
        final String name = simple(entry);
        return name.endsWith("UseCase") && name.length() > "UseCase".length()
            ? name.substring(0, name.length() - "UseCase".length()) : name;
    }

    /** Kind of element. */
    public enum Kind {
        /** The system of all applications. */
        SYSTEM,
        /** An application of the workspace. */
        APPLICATION,
        /** A declared part: bounded context, subdomain or area. */
        PART,
        /** A Maven module. */
        MODULE,
        /** A use case. */
        USE_CASE,
        /** A type. */
        TYPE,
        /** A table of the database. */
        TABLE,
        /** An external system. */
        EXTERNAL,
        /** A channel of messages. */
        CHANNEL,
        /** An offered or used interface. */
        INTERFACE,

        /** A frontend read from its sources. */
        FRONTEND,

        /** A route of a frontend; the application is the frontend. */
        ROUTE,

        /** An operation of a description of interfaces. */
        OPERATION,

        /** A description of interfaces, e.g. an OpenAPI specification; the application is the one it belongs to. */
        SPECIFICATION,

        /** A component or service of a frontend; the application is the frontend, the id its class name. */
        FRONTEND_ELEMENT,

        /** A channel of a contract, e.g. of an AsyncAPI description; the id is {@code specification#channel}. */
        CONTRACT_CHANNEL,

        /** A message of a contract channel; the id is the key of the channel, the label the name of the message. */
        MESSAGE,

        /**
         * An operation of a contract channel, e.g. sending or receiving in an AsyncAPI description; the id is the key
         * of the channel, the label the name of the operation.
         */
        CONTRACT_OPERATION,

        /** A BPMN process of an application; the id is its key. */
        PROCESS,

        /** A version of a process, e.g. from a further source; the id is {@code key@number}, from 1 for the leading. */
        PROCESS_VERSION,

        /** An element of a process: step, event, gateway or call; the id is {@code key#element}. */
        PROCESS_STEP,

        /** A message of a process; the id is {@code key#element} of the first element using it. */
        PROCESS_MESSAGE,

        /** An error of a process; the id is {@code key#element} of the first element using it. */
        PROCESS_ERROR,

        /** A work type a step hands to code; the id is {@code key#element} of the first step naming it. */
        WORK_TYPE,

        /** The code performing steps of processes; the id is the qualified name of its class. */
        PROCESS_PERFORMER,

        /** An environment of the deliveries; the id is its name. */
        ENVIRONMENT,

        /** A definition of deliveries, e.g. of a GitOps tool; the id is its name. */
        DELIVERY,

        /** A rendered resource; the id is {@code environment/namespace/kind/name}. */
        RESOURCE,

        /** The chart of an application in an environment; the id is the environment. */
        CHART,

        /** A file of values of an application in an environment; the id is {@code environment/path}. */
        VALUES_FILE,

        /** A component of the software catalogue; the application is the one it describes, if any. */
        CATALOG_ENTRY,

        /** A product system of the software catalogue. */
        PRODUCT_SYSTEM,

        /** A business area of the software catalogue. */
        BUSINESS_AREA,

        /** An interface of the software catalogue. */
        CATALOG_API,

        /**
         * A process in an environment it is delivered in, with the application whose models hold it; the id is the
         * environment, the label names process and environment.
         */
        PROCESS_DELIVERY,

        /** A key of the configuration an application reads; the id is the key. */
        PROPERTY,

        /**
         * A relation of the system from a client or caller to the participant it calls; the application is the
         * calling one, the id is {@code from client → to interface}, the label {@code client → to}. Its view is the
         * system.
         */
        RELATION
    }

    /**
     * Creates the reference to a relation of the system.
     *
     * @param from          calling participant
     * @param client        qualified name of the client or {@code null}
     * @param to            called participant
     * @param interfaceType qualified name of the called interface or {@code null}
     * @return the reference, labelled with the simple name of the client (or the caller) and the called participant
     */
    public static ElementRef relation(final String from, final String client, final String to,
            final String interfaceType) {
        final String id = from + " " + (client == null ? "" : client) + " → " + to + " "
            + (interfaceType == null ? "" : interfaceType);
        return new ElementRef(Kind.RELATION, from, id.strip(), (client == null ? from : simple(client)) + " → " + to);
    }
}
