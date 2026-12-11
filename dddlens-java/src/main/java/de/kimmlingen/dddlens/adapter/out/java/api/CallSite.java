package de.kimmlingen.dddlens.adapter.out.java.api;

import java.util.List;

/**
 * A call in the code of a class, with what is known of its arguments.
 *
 * @param method    method of the class that makes the call; calls in lambdas count for the method that creates them
 * @param owner     internal name of the type of the called method, e.g. {@code org/example/Client}
 * @param name      name of the called method
 * @param arguments arguments in order
 * @param receiver  object the method is called on, as far as known; {@code null} for static calls
 */
public record CallSite(String method, String owner, String name, List<Argument> arguments, Argument receiver) {

    /**
     * Copies the arguments.
     *
     * @param method    calling method
     * @param owner     owner of the called method
     * @param name      called method
     * @param arguments arguments; {@code null} becomes empty
     * @param receiver  receiver or {@code null}
     */
    public CallSite {
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
    }

    /**
     * Tells whether the called type starts with one of the prefixes.
     *
     * @param prefixes prefixes of internal names
     * @return {@code true} if one matches
     */
    public boolean ownerStartsWith(final List<String> prefixes) {
        return prefixes.stream().anyMatch(owner::startsWith);
    }

    /**
     * What is known of an argument.
     *
     * @param text  constant text, also a constant beginning of a concatenation; {@code null} if not constant
     * @param field qualified name of the field the value comes from, e.g. a constant of an enum or an injected
     *              field; {@code null} if none
     * @param type  binary name of the type the code knows for the value, e.g. from {@code new}, a cast, a field, a
     *              parameter or the result of a call; {@code null} if unknown or primitive
     */
    public record Argument(String text, String field, String type) {

        /**
         * Creates an argument without known type.
         *
         * @param text  constant text or {@code null}
         * @param field field or {@code null}
         */
        public Argument(final String text, final String field) {
            this(text, field, null);
        }

        /**
         * Tells whether the argument is a constant text.
         *
         * @return {@code true} with a text
         */
        public boolean constant() {
            return text != null;
        }

        /**
         * Returns the constant text if it is not blank.
         *
         * @return the stripped text; {@code null} if there is none
         */
        public String nonBlankText() {
            return text != null && !text.isBlank() ? text.strip() : null;
        }
    }
}
