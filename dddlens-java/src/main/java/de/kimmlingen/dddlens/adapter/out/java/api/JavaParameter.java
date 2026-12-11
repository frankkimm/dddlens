package de.kimmlingen.dddlens.adapter.out.java.api;

/**
 * Parameter of a method.
 */
public interface JavaParameter extends Annotated {

    /**
     * Returns the name of the parameter as compiled.
     *
     * @return the name; {@code null} if the class file keeps no names
     */
    String name();

    /**
     * Returns the type of the parameter.
     *
     * @return the type
     */
    JavaTypeRef type();
}
