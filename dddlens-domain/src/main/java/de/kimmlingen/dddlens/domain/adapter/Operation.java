package de.kimmlingen.dddlens.domain.adapter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Public method of an interface or type, as declared.
 *
 * @param name       method name
 * @param returnType declared return type in short form, e.g. {@code Optional<Order>}
 * @param parameters parameters in declaration order
 * @param http       HTTP method and path, {@code null} if the method declares none
 */
public record Operation(String name, String returnType, List<Parameter> parameters, HttpEndpoint http) {

    /**
     * Validates the components and copies the list.
     *
     * @param name       method name
     * @param returnType return type
     * @param parameters parameters; {@code null} becomes empty
     * @param http       HTTP endpoint or {@code null}
     */
    public Operation {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(returnType, "returnType");
        parameters = parameters == null ? List.of() : List.copyOf(parameters);
    }

    /**
     * Creates an operation without HTTP endpoint.
     *
     * @param name       method name
     * @param returnType return type
     * @param parameters parameters; {@code null} becomes empty
     */
    public Operation(final String name, final String returnType, final List<Parameter> parameters) {
        this(name, returnType, parameters, null);
    }

    /**
     * The HTTP endpoint, if the method declares one.
     *
     * @return the endpoint
     */
    public Optional<HttpEndpoint> endpoint() {
        return Optional.ofNullable(http);
    }

    /**
     * The same operation with another type path of its endpoint; without endpoint the operation is returned as is.
     *
     * @param typePath the type path, e.g. of the implementing class
     * @return the operation
     */
    public Operation withTypePath(final String typePath) {
        return http == null ? this : new Operation(name, returnType, parameters, http.withTypePath(typePath));
    }

    /**
     * Parameter of an operation.
     *
     * @param name   parameter name, {@code null} if the class file does not contain it
     * @param type   declared type in short form
     * @param simple {@code true} if the type is a simple value such as a primitive, a string, a number or a date,
     *               whose meaning only the name tells
     */
    public record Parameter(String name, String type, boolean simple) {

        /**
         * Validates the components.
         *
         * @param name   parameter name or {@code null}
         * @param type   declared type
         * @param simple simple value
         */
        public Parameter {
            Objects.requireNonNull(type, "type");
        }
    }
}
