package de.kimmlingen.dddlens.adapter.out.java.api;

/**
 * A call of a factory a technology names, e.g. the creation of a queue or a topic from an address, with the
 * comparison the branch of the call depends on.
 *
 * @param method    name of the calling method
 * @param factory   name of the factory method, e.g. {@code createQueue}
 * @param argument  what is known of its first argument
 * @param condition comparison of a field with an enum constant the call depends on, or {@code null}
 */
public record Creation(String method, String factory, CallSite.Argument argument, Condition condition) {

    /**
     * A comparison of a field of the class with a constant of an enum, e.g. {@code routing == Routing.MULTICAST}.
     *
     * @param field    name of the field of the class
     * @param constant name of the enum constant
     * @param equal    {@code true} in the branch where both are the same
     */
    public record Condition(String field, String constant, boolean equal) {
    }
}
