package de.kimmlingen.dddlens.adapter.out.java.api;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.spi.DddlensExtension;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A technology of the language Java, e.g. Spring Web, Jakarta REST or Kafka. The language reads the class files once
 * and asks every technology at the points where a technology may contribute; each answer method does nothing unless
 * the technology overrides it. A technology works on the types of this package only and knows nothing of the other
 * technologies; patterns that several share are building blocks of this package ({@link Listeners},
 * {@link Senders}, {@link ClientCalls}, {@link PathMappings}).
 *
 * <p>Found through the {@link java.util.ServiceLoader} under
 * {@code META-INF/services/de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology}. Asked in the order of the
 * identifiers.</p>
 */
public interface JavaTechnology extends DddlensExtension {

    // ---------------------------------------------------------------------------------------- inbound HTTP

    /**
     * Tells whether a concrete class serves HTTP requests, e.g. a controller or resource.
     *
     * @param type the class
     * @param code the code of the application
     * @return {@code true} if it does
     */
    default boolean controller(final JavaType type, final JavaCode code) {
        return false;
    }

    /**
     * Reads the endpoints a controller or resource declares itself, also through the methods it inherits.
     *
     * @param type the class
     * @param code the code of the application
     * @return the endpoints in order of the methods; empty if the technology declares none on it
     */
    default List<Operation> endpoints(final JavaType type, final JavaCode code) {
        return List.of();
    }

    /**
     * Reads the path a type declares itself, e.g. on a resource or a client interface.
     *
     * @param type the type
     * @return the path; empty without one
     */
    default Optional<String> path(final JavaType type) {
        return Optional.empty();
    }

    /**
     * Reads the endpoint a method of an interface or resource declares.
     *
     * @param method   the method
     * @param typePath path of the type, empty without one
     * @return the endpoint; empty if the method declares none
     */
    default Optional<HttpEndpoint> endpoint(final JavaMethod method, final String typePath) {
        return Optional.empty();
    }

    /**
     * Reads the operations of a declared client interface from mappings of the technology.
     *
     * @param client   the interface
     * @param typePath path for all methods, e.g. of the declaration; {@code null} to take the mapping of the
     *                 interface
     * @param code     the code of the application
     * @return the operations with endpoint where one is declared; empty if the technology declares none on it
     */
    default List<Operation> clientOperations(final JavaType client, final String typePath, final JavaCode code) {
        return List.of();
    }

    // ---------------------------------------------------------------------------------------- HTTP clients

    /**
     * Reads the declaration of a declared client: name, address and path.
     *
     * @param type the interface
     * @return the declaration; empty if it is no declared client of the technology
     */
    default Optional<DeclaredClient> declaredClient(final JavaType type) {
        return Optional.empty();
    }

    /**
     * Tells whether an interface is a client described with the annotations of resources.
     *
     * @param type the interface
     * @return {@code true} if it is
     */
    default boolean restClient(final JavaType type) {
        return false;
    }

    /**
     * Reads the key under which the configuration names the partner system of a client described with the
     * annotations of resources.
     *
     * @param type the interface
     * @return the key; empty if the client names none
     */
    default Optional<String> restClientKey(final JavaType type) {
        return Optional.empty();
    }

    /**
     * Reads the HTTP calls of a class that calls a client library of the technology itself.
     *
     * @param type the class
     * @param code the code of the application
     * @return the client; empty if the class makes no such call
     */
    default Optional<ClientUse> programmaticClient(final JavaType type, final JavaCode code) {
        return Optional.empty();
    }

    // ------------------------------------------------------------------------------------------- messaging

    /**
     * Reads the channels a class receives from.
     *
     * @param type the class
     * @param code the code of the application
     * @return the channels; empty if it receives nothing through the technology
     */
    default List<MessageChannel> received(final JavaType type, final JavaCode code) {
        return List.of();
    }

    /**
     * Reads the channels a class sends to.
     *
     * @param type the class
     * @param code the code of the application
     * @return the channels; empty if it sends nothing through the technology
     */
    default List<MessageChannel> sent(final JavaType type, final JavaCode code) {
        return List.of();
    }

    // -------------------------------------------------------------------------------------------- database

    /**
     * Reads the mapping of a persistence type to its table.
     *
     * @param type the type
     * @param code the code of the application
     * @return the mapping; empty if it is no persistence type of the technology
     */
    default Optional<EntityMapping> entity(final JavaType type, final JavaCode code) {
        return Optional.empty();
    }

    /**
     * Reads the persistence type a repository manages through a generic supertype of the technology.
     *
     * @param repository the repository
     * @param code       the code of the application
     * @return the persistence type; empty if the repository is none of the technology
     */
    default Optional<JavaType> managedEntity(final JavaType repository, final JavaCode code) {
        return Optional.empty();
    }

    /**
     * Tells whether a type is a repository of the technology, also through supertypes of its supertypes.
     *
     * @param type the type
     * @param code the code of the application
     * @return {@code true} if it is
     */
    default boolean repository(final JavaType type, final JavaCode code) {
        return false;
    }

    /**
     * Tells how a type accesses the database through the technology.
     *
     * @param type the type
     * @param code the code of the application
     * @return the access; empty if the type shows none of the technology
     */
    default Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        return Optional.empty();
    }

    /**
     * Tells whether a call accesses the database directly, e.g. through an entity manager.
     *
     * @param owner  binary name of the called type
     * @param method name of the called method
     * @return the name of the type to show for the call; empty if the call is none of the technology
     */
    default Optional<String> databaseCall(final String owner, final String method) {
        return Optional.empty();
    }

    // --------------------------------------------------------------------------------------------- mappers

    /**
     * Tells whether a type is a mapper of the technology.
     *
     * @param type the type
     * @return {@code true} if it is
     */
    default boolean mapper(final JavaType type) {
        return false;
    }

    /**
     * Reads the mappers a mapper of the technology includes.
     *
     * @param mapper the mapper
     * @return binary names of the included mappers, in declaration order
     */
    default List<String> mapperUses(final JavaType mapper) {
        return List.of();
    }

    /**
     * Tells whether a parameter of a mapping method is the target the method writes to.
     *
     * @param parameter the parameter
     * @return {@code true} if it is
     */
    default boolean mappingTarget(final JavaParameter parameter) {
        return false;
    }

    // ------------------------------------------------------------------------------------ configuration

    /**
     * Returns the configuration value a field is injected with through the technology.
     *
     * @param field the field
     * @return the value or key, e.g. {@code ${partner.url}}; empty if the technology does not inject it
     */
    default Optional<String> configuredValue(final JavaField field) {
        return Optional.empty();
    }

    /**
     * Returns the configuration value a constructor or method parameter is injected with through the technology;
     * a field set from such a constructor parameter carries the same value.
     *
     * @param parameter the parameter
     * @return the value or key, e.g. {@code ${partner.url}}; empty if the technology does not inject it
     */
    default Optional<String> configuredValue(final JavaParameter parameter) {
        return Optional.empty();
    }

    /**
     * Returns calls that make an object from their first argument, e.g. a destination from its name, so that the
     * value of the argument stays known for the object: {@code jakarta/jms/Session#createQueue}.
     *
     * @return calls as internal name of the owner, {@code #} and method name
     */
    default Set<String> valueFactories() {
        return Set.of();
    }

    /**
     * Returns calls that serialise their first argument, e.g. into the text of a message, so that a channel sending
     * the result in the same method knows the type of its messages:
     * {@code com/fasterxml/jackson/databind/ObjectMapper#writeValueAsString}.
     *
     * @return calls as internal name of the owner, {@code #} and method name
     */
    default Set<String> serializers() {
        return Set.of();
    }

    // ------------------------------------------------------------------------------------------- hints

    /**
     * Tells dddlens what it cannot know itself: the groups of the libraries of the technology, its packages of
     * technical frameworks and the annotations that mark inbound interfaces, services or persistence types.
     *
     * @param hints the hints being collected
     */
    default void hints(final TechnologyHints.Builder hints) {
        // no hints
    }

    // ------------------------------------------------------------------------------------------- processes

    /**
     * Returns what the code of the application does with business processes of an engine: the performers of steps
     * with their work types, deployed models, sent messages, started processes, thrown errors, written variables
     * and named elements. A work type taken from the configuration is given as placeholder {@code ${key}}, with the
     * source {@link ProcessCode.TypeSource#CONFIGURATION}; dddlens puts in the values of the configuration files.
     *
     * @param code the code of the application
     * @return what the code does; {@link ProcessCode#NONE} by default
     */
    default ProcessCode processes(final JavaCode code) {
        return ProcessCode.NONE;
    }

    // ------------------------------------------------------------------------------------- missing classes

    /**
     * Returns the names of the types by which the technology recognises interfaces, to report sources that miss
     * them on the class path.
     *
     * @return binary names
     */
    default Set<String> recognisedTypes() {
        return Set.of();
    }
}
