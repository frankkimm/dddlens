package de.kimmlingen.dddlens.application.adaptermodel.model;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;

/**
 * Read access to the code of the outbound adapters, for sequence diagrams: which adapters implement a port and which
 * persistence steps an adapter method performs.
 */
public interface AdapterCode extends AutoCloseable {

    /**
     * Step of an adapter method towards a persistence participant.
     *
     * @param participant binary name of the participant (e.g. a repository) or a fixed key
     * @param name        displayed name
     * @param stereotype  stereotype of the participant, e.g. {@code JpaRepository}
     * @param method      name of the called method
     */
    record Step(String participant, String name, String stereotype, String method) {
    }

    /**
     * Returns the concrete outbound adapters implementing a port.
     *
     * @param port the port
     * @return the adapters, sorted by name
     */
    List<TypeRef> adapters(TypeRef port);

    /**
     * Returns the persistence steps of an adapter method in source order: calls of own repositories and helpers of
     * the adapter, the {@code EntityManager} and executed update queries; own private methods and lambdas are
     * inlined, mappers, entities, getters and all other calls are left out.
     *
     * @param adapter        the adapter
     * @param method         name of the method
     * @param parameterCount number of parameters, negative for any; with overloads the first matching non-synthetic
     *                       method counts
     * @return the steps; empty if class or method are missing
     */
    List<Step> steps(TypeRef adapter, String method, int parameterCount);

    /**
     * Call of a method of another class.
     *
     * @param owner  the called class
     * @param method name of the called method
     */
    record Call(TypeRef owner, String method) {
    }

    /**
     * Returns all calls of a method to other classes in source order, own private methods and lambdas inlined; for
     * the views of the use cases, e.g. which use case an endpoint of a controller calls.
     *
     * @param type           the class
     * @param method         name of the method
     * @param parameterCount number of parameters, negative for any; with overloads the first matching non-synthetic
     *                       method counts
     * @return the calls; empty if class or method are missing
     */
    default List<Call> calls(final TypeRef type, final String method, final int parameterCount) {
        return List.of();
    }

    /**
     * Returns the own methods of the class a method reaches through its private helpers and lambdas, the method
     * itself excluded; e.g. the helper of an adapter that actually sends a message.
     *
     * @param type           the class
     * @param method         name of the method
     * @param parameterCount number of parameters, negative for any; with overloads the first matching non-synthetic
     *                       method counts
     * @return the reached methods as calls of the class itself; empty if class or method are missing
     */
    default List<Call> ownMethods(final TypeRef type, final String method, final int parameterCount) {
        return List.of();
    }

    /**
     * Releases the class files.
     */
    @Override
    void close();
}
