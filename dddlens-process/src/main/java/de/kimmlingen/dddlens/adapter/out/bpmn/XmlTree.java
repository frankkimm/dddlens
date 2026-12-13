package de.kimmlingen.dddlens.adapter.out.bpmn;

import java.io.ByteArrayInputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * A small tree of an XML document, read with StAX without schema. Document type declarations and with them external
 * entities are rejected, so reading a file never reaches outside it.
 */
final class XmlTree {

    private XmlTree() {
    }

    /**
     * An element of the tree.
     *
     * @param namespace  namespace; empty without one
     * @param name       local name
     * @param attributes attributes without namespace by local name, with namespace as {@code {namespace}name}
     * @param text       text directly inside, stripped
     * @param children   child elements in document order
     * @param line       line of the start tag
     */
    record Node(String namespace, String name, Map<String, String> attributes, String text, List<Node> children,
            int line) {

        /**
         * Returns an attribute without namespace.
         *
         * @param attribute local name
         * @return the value, or {@code null}
         */
        String attribute(final String attribute) {
            final String value = attributes.get(attribute);
            return value == null || value.isBlank() ? null : value.strip();
        }

        /**
         * Returns the children of a namespace and name.
         *
         * @param childNamespace namespace
         * @param childName      local name
         * @return the children in document order
         */
        List<Node> children(final String childNamespace, final String childName) {
            return children.stream().filter(child -> child.namespace.equals(childNamespace)
                && child.name.equals(childName)).toList();
        }

        /**
         * Returns the first child of a namespace and name.
         *
         * @param childNamespace namespace
         * @param childName      local name
         * @return the child, or {@code null}
         */
        Node child(final String childNamespace, final String childName) {
            return children.stream().filter(child -> child.namespace.equals(childNamespace)
                && child.name.equals(childName)).findFirst().orElse(null);
        }
    }

    /**
     * Reads a document.
     *
     * @param content the bytes of the document
     * @return its root element
     * @throws XMLStreamException if the document is not well-formed or declares a document type
     */
    static Node read(final byte[] content) throws XMLStreamException {
        final XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        final XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(content));
        try {
            final Deque<Builder> open = new ArrayDeque<>();
            Node root = null;
            while (reader.hasNext()) {
                final int event = reader.next();
                switch (event) {
                    case XMLStreamConstants.DTD -> throw new XMLStreamException(
                        "a document type declaration is not allowed");
                    case XMLStreamConstants.ENTITY_REFERENCE -> throw new XMLStreamException(
                        "an entity reference is not allowed");
                    case XMLStreamConstants.START_ELEMENT -> {
                        final Map<String, String> attributes = new LinkedHashMap<>();
                        for (int i = 0; i < reader.getAttributeCount(); i++) {
                            final String namespace = reader.getAttributeNamespace(i);
                            final String local = reader.getAttributeLocalName(i);
                            attributes.put(namespace == null || namespace.isEmpty() ? local
                                : "{" + namespace + "}" + local, reader.getAttributeValue(i));
                        }
                        final String namespace = reader.getNamespaceURI();
                        open.push(new Builder(namespace == null ? "" : namespace, reader.getLocalName(), attributes,
                            reader.getLocation().getLineNumber()));
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> {
                        if (!open.isEmpty()) {
                            open.peek().text.append(reader.getText());
                        }
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        final Builder done = open.pop();
                        final Node node = new Node(done.namespace, done.name, Map.copyOf(done.attributes),
                            done.text.toString().strip(), List.copyOf(done.children), done.line);
                        if (open.isEmpty()) {
                            root = node;
                        } else {
                            open.peek().children.add(node);
                        }
                    }
                    default -> {
                        // comments, processing instructions and white space carry nothing
                    }
                }
            }
            if (root == null) {
                throw new XMLStreamException("the document has no root element");
            }
            return root;
        } finally {
            reader.close();
        }
    }

    /** An element being read. */
    private static final class Builder {

        private final String namespace;

        private final String name;

        private final Map<String, String> attributes;

        private final int line;

        private final StringBuilder text = new StringBuilder();

        private final List<Node> children = new ArrayList<>();

        private Builder(final String namespace, final String name, final Map<String, String> attributes,
                final int line) {
            this.namespace = namespace;
            this.name = name;
            this.attributes = attributes;
            this.line = line;
        }
    }
}
