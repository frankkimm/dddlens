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
 * @param line      source line of the call; 0 if unknown
 */
public record CallSite(String method, String owner, String name, List<Argument> arguments, Argument receiver,
        int line) {

    /**
     * Copies the arguments.
     *
     * @param method    calling method
     * @param owner     owner of the called method
     * @param name      called method
     * @param arguments arguments; {@code null} becomes empty
     * @param receiver  receiver or {@code null}
     * @param line      line; negative becomes 0
     */
    public CallSite {
        arguments = arguments == null ? List.of() : List.copyOf(arguments);
        line = Math.max(0, line);
    }

    /**
     * Creates a call whose line is unknown.
     *
     * @param method    calling method
     * @param owner     owner of the called method
     * @param name      called method
     * @param arguments arguments; {@code null} becomes empty
     * @param receiver  receiver or {@code null}
     */
    public CallSite(final String method, final String owner, final String name, final List<Argument> arguments,
            final Argument receiver) {
        this(method, owner, name, arguments, receiver, 0);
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
     * @param call  for the result of a call of a method without parameters, the called method as
     *              {@code binaryOwner#name}; {@code null} otherwise
     * @param parameter index of the parameter of the calling method the value comes from, {@code -1} if none
     */
    public record Argument(String text, String field, String type, String call, int parameter) {

        /**
         * Creates an argument that does not come from a parameter of the calling method.
         *
         * @param text  constant text or {@code null}
         * @param field field or {@code null}
         * @param type  type or {@code null}
         * @param call  called method without parameters or {@code null}
         */
        public Argument(final String text, final String field, final String type, final String call) {
            this(text, field, type, call, -1);
        }

        /**
         * Creates an argument that is not the result of a call.
         *
         * @param text  constant text or {@code null}
         * @param field field or {@code null}
         * @param type  type or {@code null}
         */
        public Argument(final String text, final String field, final String type) {
            this(text, field, type, null);
        }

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
