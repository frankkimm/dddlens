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
        CONTRACT_CHANNEL
    }
}
