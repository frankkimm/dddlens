package de.kimmlingen.dddlens.adapter.out.java.liquibase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Reads the foreign keys from the Liquibase changelogs below a class-path directory of the analysed entries and
 * the class path.
 *
 * <p>{@code addForeignKeyConstraint} and {@code dropForeignKeyConstraint} in YAML and XML changelogs are evaluated.
 * The files are processed sorted by their path, within a file in document order; a later
 * {@code dropForeignKeyConstraint} removes the foreign key of the same name and table again.
 */
public class LiquibaseForeignKeysAdapter implements SchemaPort {

    private static final String ADD = "addForeignKeyConstraint";

    private static final String DROP = "dropForeignKeyConstraint";

    private final ObjectMapper yaml = new YAMLMapper();

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<ForeignKey> foreignKeys(final AnalysisInput input, final String directory) {
        final List<ForeignKey> keys = new ArrayList<>();
        if (directory == null || directory.isBlank()) {
            return keys;
        }
        final String prefix = directory.replace('\\', '/').replaceAll("^/+|/+$", "") + "/";
        files(input, prefix).forEach((path, content) -> {
            final String name = path.toLowerCase(Locale.ROOT);
            if (name.endsWith(".yaml") || name.endsWith(".yml")) {
                readYaml(path, content, keys);
            } else if (name.endsWith(".xml")) {
                readXml(path, content, keys);
            }
        });
        return keys;
    }

    /**
     * Collects the changelog files of all analysed entries, keyed and sorted by their path below the directory. If
     * several entries contain the same path, the first one wins, as on a class path.
     */
    private static Map<String, byte[]> files(final AnalysisInput input, final String prefix) {
        final Map<String, byte[]> files = new TreeMap<>();
        final List<Path> entries = new ArrayList<>(input.analysisEntries());
        entries.addAll(input.classpath());
        for (final Path entry : entries) {
            try {
                if (Files.isDirectory(entry)) {
                    final Path root = entry.resolve(prefix);
                    if (Files.isDirectory(root)) {
                        try (Stream<Path> paths = Files.walk(root)) {
                            for (final Path file : paths.filter(Files::isRegularFile).toList()) {
                                files.putIfAbsent(entry.relativize(file).toString().replace('\\', '/'),
                                    Files.readAllBytes(file));
                            }
                        }
                    }
                } else if (Files.isRegularFile(entry)) {
                    try (ZipFile archive = new ZipFile(entry.toFile())) {
                        for (final ZipEntry file : archive.stream().filter(e -> !e.isDirectory())
                            .filter(e -> e.getName().startsWith(prefix)).toList()) {
                            files.putIfAbsent(file.getName(), archive.getInputStream(file).readAllBytes());
                        }
                    }
                }
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.UNREADABLE_CLASSES,
                    "Cannot read changelogs in " + entry + ": " + e.getMessage(), e);
            }
        }
        return files;
    }

    private void readYaml(final String path, final byte[] content, final List<ForeignKey> keys) {
        try {
            visit(yaml.readTree(content), keys);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.UNREADABLE_CLASSES, "Cannot read changelog " + path, e);
        }
    }

    private static void visit(final JsonNode node, final List<ForeignKey> keys) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> visit(child, keys));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        final Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            final Map.Entry<String, JsonNode> field = fields.next();
            final JsonNode value = field.getValue();
            if (ADD.equals(field.getKey())) {
                keys.add(foreignKey(property -> text(value, property)));
            } else if (DROP.equals(field.getKey())) {
                drop(keys, text(value, "baseTableName"), text(value, "constraintName"));
            } else {
                visit(value, keys);
            }
        }
    }

    private static String text(final JsonNode node, final String property) {
        final JsonNode value = node.get(property);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static void readXml(final String path, final byte[] content, final List<ForeignKey> keys) {
        try {
            final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            visit(factory.newDocumentBuilder().parse(new ByteArrayInputStream(content)).getDocumentElement(), keys);
        } catch (final ParserConfigurationException | SAXException | IOException e) {
            throw new DddlensException(DddlensException.UNREADABLE_CLASSES, "Changelog " + path + " is no valid XML",
                e);
        }
    }

    private static void visit(final Element element, final List<ForeignKey> keys) {
        final String name = element.getLocalName() == null ? element.getTagName() : element.getLocalName();
        if (ADD.equals(name)) {
            keys.add(foreignKey(property -> attribute(element, property)));
            return;
        }
        if (DROP.equals(name)) {
            drop(keys, attribute(element, "baseTableName"), attribute(element, "constraintName"));
            return;
        }
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element childElement) {
                visit(childElement, keys);
            }
        }
    }

    private static String attribute(final Element element, final String name) {
        return element.hasAttribute(name) ? element.getAttribute(name) : null;
    }

    private static ForeignKey foreignKey(final Function<String, String> property) {
        return new ForeignKey(property.apply("constraintName"), property.apply("baseTableName"),
            property.apply("baseColumnNames"), property.apply("referencedTableName"),
            property.apply("referencedColumnNames"));
    }

    private static void drop(final List<ForeignKey> keys, final String baseTable, final String constraintName) {
        if (baseTable == null || constraintName == null) {
            return;
        }
        keys.removeIf(key -> key.baseTable().equalsIgnoreCase(baseTable)
            && constraintName.equalsIgnoreCase(key.name()));
    }
}
