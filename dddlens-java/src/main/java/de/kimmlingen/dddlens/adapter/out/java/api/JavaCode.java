package de.kimmlingen.dddlens.adapter.out.java.api;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The code of an application as the language Java offers it to its technologies: own types, types of the class
 * path, calls and constants, resources. Read once per run; nothing is loaded.
 */
public interface JavaCode {

    /**
     * Returns the own types of the application (below its base package) in the analysed entries.
     *
     * @return the types by binary name, sorted
     */
    List<JavaType> types();

    /**
     * Finds an own type of the analysed entries.
     *
     * @param name binary name
     * @return the type; empty if it is no own analysed type
     */
    Optional<JavaType> find(String name);

    /**
     * Describes any type of the analysed entries or the class path.
     *
     * @param name binary name
     * @return the type; empty if it is on neither
     */
    Optional<JavaType> describe(String name);

    /**
     * Tells whether a type belongs to the application, i.e. lies below its base package.
     *
     * @param name binary name
     * @return {@code true} for an own type
     */
    boolean own(String name);

    /**
     * Returns the binary names of all supertypes of a type, also those reached through other supertypes.
     *
     * @param type the type
     * @return the names, in order of discovery
     */
    Set<String> allSupertypes(JavaType type);

    /**
     * Returns the types a type read from the sources refers to that were found neither in the project nor in a
     * dependency, e.g. an interface the build generates from a description of interfaces; the compiler leaves them
     * out of the class.
     *
     * @param type binary name of the type
     * @return the names of the missing types as the compiler reports them; empty for a type read from classes
     */
    default Set<String> missingTypes(final String type) {
        return Set.of();
    }

    /**
     * Returns the calls a class makes, with the known values of their arguments.
     *
     * @param type the class
     * @return the calls in order
     */
    List<CallSite> calls(JavaType type);

    /**
     * Tells whether a call serialises its first argument, e.g. into the text of a message, as the technologies name
     * such calls.
     *
     * @param site the call
     * @return {@code true} if it serialises
     */
    default boolean serializes(final CallSite site) {
        return false;
    }

    /**
     * Returns the calls of the factories the technologies name, e.g. the creation of a queue from an address, with
     * the comparison their branch depends on.
     *
     * @param type the class
     * @return the calls in order; empty if the code does not follow them
     */
    default List<Creation> creations(final JavaType type) {
        return List.of();
    }

    /**
     * Returns the values the methods without parameters of a type return, e.g. the job type an implementation of an
     * interface names in {@code type()}.
     *
     * @param type the type
     * @return the values in order of the methods; empty if the code is unknown
     */
    default List<ReturnValue> returns(final JavaType type) {
        return List.of();
    }

    /**
     * A value a method without parameters returns.
     *
     * @param method name of the method
     * @param value  what is known of the value
     */
    record ReturnValue(String method, CallSite.Argument value) {
    }

    /**
     * Returns the value of a {@code static final} text field, or of a {@code final} text field whose initial value
     * is a constant.
     *
     * @param field qualified name of the field, e.g. {@code org.example.Topics.ORDERS}
     * @return the value; empty if it is unknown
     */
    Optional<String> constant(String field);

    /**
     * Returns the configuration value a field is injected with, as the technologies read it, e.g.
     * {@code ${partner.url}}.
     *
     * @param field the field
     * @return the value or key; empty if no technology injects the field from the configuration
     */
    Optional<String> configuredValue(JavaField field);

    /**
     * Tells whether the class file of a type contains a text, e.g. the name of another type or a query.
     *
     * @param type   the type
     * @param search regular expression
     * @return {@code true} if it matches somewhere in the class file
     */
    boolean classFileContains(JavaType type, String search);

    /**
     * Returns the class file of a type, for technologies that read the byte code themselves, e.g. routes registered
     * in code.
     *
     * @param type the type
     * @return the bytes of the class file; empty if it is not available
     */
    default Optional<byte[]> classFile(final JavaType type) {
        return Optional.empty();
    }

    /**
     * Returns the analysed entries, folders or archives, to look for resources such as XML mappers.
     *
     * @return the entries
     */
    List<Path> entries();
}
