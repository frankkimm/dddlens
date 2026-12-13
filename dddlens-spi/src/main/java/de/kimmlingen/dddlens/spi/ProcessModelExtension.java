package de.kimmlingen.dddlens.spi;

import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Extension point for the dialect of one engine in process models: reads the extension elements the engine writes
 * into a model, e.g. the work type of a step, and maps them onto the general terms of dddlens. The reader of the
 * models passes every element with its extension elements; a dialect reads only the namespaces it names.
 */
public interface ProcessModelExtension extends DddlensExtension {

    /**
     * Names the namespaces of the extension elements this dialect reads.
     *
     * @return the namespaces, e.g. {@code http://example.org/schema/engine/1.0}
     */
    Set<String> namespaces();

    /**
     * Adds what the extension elements of an element say to it.
     *
     * @param element    the element as the reader read it
     * @param extensions its extension elements in the namespaces of this dialect
     * @param notes      takes what the model leaves open, e.g. an empty property, as text for a hint
     * @return the element with the information of the engine
     */
    ProcessElement read(ProcessElement element, List<ExtensionElement> extensions, Consumer<String> notes);

    /**
     * Adds what the extension elements of a message say to it, e.g. its correlation key.
     *
     * @param message    the message as the reader read it
     * @param extensions its extension elements in the namespaces of this dialect
     * @param notes      takes what the model leaves open
     * @return the message with the information of the engine
     */
    default ProcessMessage readMessage(final ProcessMessage message, final List<ExtensionElement> extensions,
            final Consumer<String> notes) {
        return message;
    }

    /**
     * Names the variables an expression of this engine reads, e.g. the condition of a sequence flow. The expression
     * is not evaluated; only the names it refers to count.
     *
     * @param expression the expression as the model writes it
     * @return the names; empty if the expression is none of this engine
     */
    default Set<String> variables(final String expression) {
        return Set.of();
    }

    /**
     * An extension element of a model, read without schema: namespace, local name, attributes, text and children.
     *
     * @param namespace  namespace
     * @param name       local name
     * @param attributes attributes by local name
     * @param text       text content without the children, stripped; empty if none
     * @param children   child elements in the order of the model
     */
    record ExtensionElement(String namespace, String name, Map<String, String> attributes, String text,
            List<ExtensionElement> children) {

        /**
         * Copies the collections.
         *
         * @param namespace  namespace; {@code null} becomes empty
         * @param name       name; not {@code null}
         * @param attributes attributes; {@code null} becomes empty
         * @param text       text; {@code null} becomes empty
         * @param children   children; {@code null} becomes empty
         */
        public ExtensionElement {
            namespace = namespace == null ? "" : namespace;
            if (name == null) {
                throw new IllegalArgumentException("an extension element needs a name");
            }
            attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
            text = text == null ? "" : text.strip();
            children = children == null ? List.of() : List.copyOf(children);
        }

        /**
         * Returns an attribute.
         *
         * @param attribute local name of the attribute
         * @return its value, or {@code null} if absent
         */
        public String attribute(final String attribute) {
            return attributes.get(attribute);
        }

        /**
         * Returns the children of one name, at any depth below this element.
         *
         * @param childName local name
         * @return the elements in the order of the model
         */
        public List<ExtensionElement> all(final String childName) {
            final java.util.ArrayList<ExtensionElement> result = new java.util.ArrayList<>();
            for (final ExtensionElement child : children) {
                if (child.name.equals(childName)) {
                    result.add(child);
                }
                result.addAll(child.all(childName));
            }
            return result;
        }
    }
}
