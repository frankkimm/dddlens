package de.kimmlingen.dddlens.domain.context;

/**
 * Bounded context of the system model: an application, or one of its parts if the application declares its parts as
 * bounded contexts.
 *
 * @param name           name; for an implicit bounded context the name of the application
 * @param sharedKernel   {@code true} for a shared kernel
 * @param classification declared classification; {@code null} if none
 * @param implicit       {@code true} if the application declares no parts and is one bounded context as a whole
 */
public record BoundedContext(String name, boolean sharedKernel, Classification classification, boolean implicit) {

    /**
     * Validates the components.
     *
     * @param name           not blank
     * @param sharedKernel   shared kernel
     * @param classification classification or {@code null}
     * @param implicit       implicit
     */
    public BoundedContext {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("a bounded context needs a name");
        }
    }

    /**
     * Creates the implicit bounded context of an application without declared parts.
     *
     * @param application    name of the application
     * @param classification classification of the application or {@code null}
     * @return the bounded context
     */
    public static BoundedContext implicit(final String application, final Classification classification) {
        return new BoundedContext(application, false, classification, true);
    }
}
