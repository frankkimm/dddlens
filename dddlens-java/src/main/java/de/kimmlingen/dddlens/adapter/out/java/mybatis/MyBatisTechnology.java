package de.kimmlingen.dddlens.adapter.out.java.mybatis;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.spi.Extension;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * MyBatis: mappers declared by {@code @Mapper}, by statement annotations or by an XML mapper among the resources of
 * the analysed entries.
 */
public class MyBatisTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-mybatis";

    /** The access through mappers of MyBatis. */
    public static final Access ACCESS = new Access("MYBATIS", "MyBatis", 40);

    private static final String ANNOTATIONS = "org.apache.ibatis.annotations.";

    private static final Set<String> STATEMENTS = Set.of("Select", "Insert", "Update", "Delete", "SelectProvider",
        "InsertProvider", "UpdateProvider", "DeleteProvider");

    private static final Pattern MAPPER_NAMESPACE = Pattern.compile("<mapper\\s+namespace\\s*=\\s*\"([^\"]+)\"");

    private static final long MAX_XML_SIZE = 1_000_000;

    private final Map<JavaCode, Set<String>> xmlMappers = new WeakHashMap<>();

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public MyBatisTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        if (type.isInterface() && (type.annotated(ANNOTATIONS + "Mapper") || xmlMappers(code).contains(type.name())
            || statements(type))) {
            return Optional.of(ACCESS);
        }
        return Optional.empty();
    }

    private synchronized Set<String> xmlMappers(final JavaCode code) {
        return xmlMappers.computeIfAbsent(code, key -> read(key.entries()));
    }

    /**
     * Whether an interface declares statements with MyBatis annotations.
     */
    private static boolean statements(final JavaType type) {
        for (final JavaMethod method : type.methods()) {
            final boolean statement = method.annotations().stream().map(annotation -> annotation.name())
                .anyMatch(name -> name.startsWith(ANNOTATIONS)
                    && STATEMENTS.contains(name.substring(ANNOTATIONS.length())));
            if (statement) {
                return true;
            }
        }
        return false;
    }

    /**
     * Namespaces of the XML mappers among the resources of the analysed entries.
     */
    private static Set<String> read(final List<Path> entries) {
        final Set<String> result = new TreeSet<>();
        for (final Path entry : entries) {
            try {
                if (Files.isDirectory(entry)) {
                    try (Stream<Path> files = Files.walk(entry)) {
                        files.filter(file -> file.toString().endsWith(".xml") && Files.isRegularFile(file))
                            .forEach(file -> namespace(file).ifPresent(result::add));
                    }
                } else if (Files.isRegularFile(entry) && entry.toString().endsWith(".jar")) {
                    try (JarFile jar = new JarFile(entry.toFile())) {
                        final Enumeration<JarEntry> jarEntries = jar.entries();
                        while (jarEntries.hasMoreElements()) {
                            final JarEntry jarEntry = jarEntries.nextElement();
                            if (jarEntry.getName().endsWith(".xml") && jarEntry.getSize() < MAX_XML_SIZE) {
                                try (InputStream in = jar.getInputStream(jarEntry)) {
                                    namespace(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                                        .ifPresent(result::add);
                                }
                            }
                        }
                    }
                }
            } catch (final IOException | RuntimeException e) {
                // An unreadable entry contributes no mapper.
            }
        }
        return result;
    }

    private static Optional<String> namespace(final Path file) {
        try {
            if (Files.size(file) > MAX_XML_SIZE) {
                return Optional.empty();
            }
            return namespace(Files.readString(file, StandardCharsets.UTF_8));
        } catch (final IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Optional<String> namespace(final String content) {
        if (!content.contains("mybatis.org") && !content.contains("ibatis")) {
            return Optional.empty();
        }
        final Matcher matcher = MAPPER_NAMESPACE.matcher(content);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }
}
