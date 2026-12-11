package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.rolemodel.model.ModulePom;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ModulePomPort;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Reads the POM next to an analysed entry with the XML parser of the JDK, without resolving parents or the effective
 * model: the coordinate and the declared dependencies are enough to tell the modules and their dependencies. Entries
 * without a readable POM are left out.
 */
public class MavenModulePomAdapter implements ModulePomPort {

    private static final Set<String> SKIPPED_SCOPES = Set.of("test", "import");

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");

    @Override
    public Map<String, ModulePom> read(final Collection<String> origins) {
        final Map<String, ModulePom> poms = new TreeMap<>();
        for (final String origin : origins) {
            if (origin != null && !origin.isBlank()) {
                pom(Path.of(origin)).ifPresent(pom -> poms.put(origin, pom));
            }
        }
        return poms;
    }

    private static Optional<ModulePom> pom(final Path entry) {
        try {
            if (Files.isDirectory(entry)) {
                final Path parent = entry.getParent();
                final Path module = parent != null && "target".equals(name(parent)) ? parent.getParent() : null;
                if (module == null) {
                    return Optional.empty();
                }
                final Optional<ModulePom> own = parse(module.resolve("pom.xml"));
                if (own.isEmpty()) {
                    return own;
                }
                return Optional.of(own.get().withAggregators(aggregators(origin(module))));
            }
            final String file = name(entry);
            if (Files.isRegularFile(entry) && (file.endsWith(".jar") || file.endsWith(".war"))) {
                final Path sibling = entry.resolveSibling(file.substring(0, file.length() - 4) + ".pom");
                final Optional<ModulePom> beside = parse(sibling);
                return beside.isPresent() ? beside : inArchive(entry);
            }
        } catch (final IOException | SAXException | ParserConfigurationException | RuntimeException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    /**
     * The folder of the module in its project: the folder of the class directory, or the folder named next to its POM
     * when the sources were compiled into a folder of their own.
     */
    private static Path origin(final Path module) throws IOException {
        final Path named = module.resolve(MODULE_DIRECTORY_FILE);
        if (Files.isRegularFile(named)) {
            final String text = Files.readString(named).strip();
            if (!text.isEmpty()) {
                return Path.of(text);
            }
        }
        return module;
    }

    /**
     * The artifacts of the aggregating POMs above a module, the nearest first: each folder above whose POM has the
     * packaging {@code pom} and names the folder below under {@code modules}. The walk ends at the first folder that
     * does not.
     *
     * @param module the folder of the module
     * @return the artifacts; empty if none names the module
     */
    static List<String> aggregators(final Path module) {
        final List<String> chain = new ArrayList<>();
        Path child = module.toAbsolutePath().normalize();
        Path folder = child.getParent();
        try {
            while (folder != null) {
                final Path file = folder.resolve("pom.xml");
                if (!Files.isRegularFile(file)) {
                    break;
                }
                final Element project;
                try (InputStream in = Files.newInputStream(file)) {
                    project = builder().parse(in).getDocumentElement();
                }
                final String artifactId = text(project, "artifactId");
                if (!"pom".equals(text(project, "packaging")) || artifactId == null || !names(project, folder,
                    child)) {
                    break;
                }
                chain.add(artifactId);
                child = folder;
                folder = folder.getParent();
            }
        } catch (final IOException | SAXException | ParserConfigurationException | RuntimeException e) {
            return List.copyOf(chain);
        }
        return List.copyOf(chain);
    }

    /**
     * Tells whether a POM names a folder under {@code modules}, also within a profile.
     */
    private static boolean names(final Element project, final Path folder, final Path child) {
        final List<Element> lists = new ArrayList<>();
        Optional.ofNullable(child(project, "modules")).ifPresent(lists::add);
        Optional.ofNullable(child(project, "profiles")).ifPresent(profiles -> children(profiles).forEach(profile ->
            Optional.ofNullable(child(profile, "modules")).ifPresent(lists::add)));
        for (final Element list : lists) {
            for (final Element entry : children(list)) {
                String path = entry.getTextContent().strip();
                if (path.endsWith("pom.xml")) {
                    path = path.substring(0, path.length() - "pom.xml".length());
                }
                if (!path.isEmpty() && folder.resolve(path).normalize().equals(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Optional<ModulePom> inArchive(final Path archive)
            throws IOException, SAXException, ParserConfigurationException {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            ZipEntry found = null;
            for (final Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                final ZipEntry entry = entries.nextElement();
                if (entry.getName().startsWith("META-INF/maven/") && entry.getName().endsWith("/pom.xml")) {
                    if (found != null) {
                        return Optional.empty();
                    }
                    found = entry;
                }
            }
            if (found == null) {
                return Optional.empty();
            }
            try (InputStream in = zip.getInputStream(found)) {
                return Optional.ofNullable(toPom(builder().parse(in)));
            }
        }
    }

    private static Optional<ModulePom> parse(final Path file)
            throws IOException, SAXException, ParserConfigurationException {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try (InputStream in = Files.newInputStream(file)) {
            return Optional.ofNullable(toPom(builder().parse(in)));
        }
    }

    /**
     * Turns a POM into its coordinate and dependencies; the group comes from the parent if the POM names none.
     */
    static ModulePom toPom(final Document document) {
        final Element project = document.getDocumentElement();
        final Element parent = child(project, "parent");
        final String artifactId = text(project, "artifactId");
        final String ownGroup = text(project, "groupId");
        final String groupId = ownGroup != null ? ownGroup : parent == null ? null : text(parent, "groupId");
        if (artifactId == null || groupId == null) {
            return null;
        }
        final String ownVersion = text(project, "version");
        final Map<String, String> properties = new HashMap<>();
        final Element declared = child(project, "properties");
        if (declared != null) {
            for (final Element property : children(declared)) {
                properties.put(property.getTagName(), property.getTextContent().strip());
            }
        }
        properties.put("project.groupId", groupId);
        properties.put("project.artifactId", artifactId);
        final String version = ownVersion != null ? ownVersion : parent == null ? null : text(parent, "version");
        if (version != null) {
            properties.put("project.version", version);
        }
        final List<ModulePom.Dependency> dependencies = new ArrayList<>();
        final Element list = child(project, "dependencies");
        if (list != null) {
            for (final Element dependency : children(list)) {
                final String group = resolve(text(dependency, "groupId"), properties);
                final String artifact = resolve(text(dependency, "artifactId"), properties);
                final String scope = text(dependency, "scope");
                if (group != null && artifact != null && (scope == null || !SKIPPED_SCOPES.contains(scope))) {
                    dependencies.add(new ModulePom.Dependency(group, artifact, scope));
                }
            }
        }
        return new ModulePom(resolve(groupId, properties), resolve(artifactId, properties), dependencies);
    }

    private static String resolve(final String value, final Map<String, String> properties) {
        if (value == null) {
            return null;
        }
        final Matcher matcher = PROPERTY.matcher(value);
        final StringBuilder resolved = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(properties.getOrDefault(matcher.group(1),
                matcher.group())));
        }
        matcher.appendTail(resolved);
        return resolved.toString();
    }

    private static DocumentBuilder builder() throws ParserConfigurationException {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder();
    }

    private static String text(final Element element, final String name) {
        final Element child = child(element, name);
        if (child == null) {
            return null;
        }
        final String text = child.getTextContent().strip();
        return text.isEmpty() ? null : text;
    }

    private static Element child(final Element element, final String name) {
        return children(element).stream().filter(child -> name.equals(child.getTagName())).findFirst().orElse(null);
    }

    private static List<Element> children(final Element element) {
        final List<Element> children = new ArrayList<>();
        for (Node node = element.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element child) {
                children.add(child);
            }
        }
        return children;
    }

    private static String name(final Path path) {
        final Path file = path.getFileName();
        return file == null ? "" : file.toString();
    }
}
