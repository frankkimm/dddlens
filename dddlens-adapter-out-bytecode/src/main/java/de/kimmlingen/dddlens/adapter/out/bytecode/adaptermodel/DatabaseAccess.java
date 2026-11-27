package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Recognises how an application accesses its database: persistence types (JPA), repositories of Spring Data or
 * Panache, and MyBatis mappers, declared by annotation or by an XML mapper among the resources.
 */
final class DatabaseAccess {

    /** Most evidence kept per kind of access. */
    private static final int EVIDENCE = 3;

    private static final Pattern MAPPER_NAMESPACE = Pattern.compile("<mapper\\s+namespace\\s*=\\s*\"([^\"]+)\"");

    private static final long MAX_XML_SIZE = 1_000_000;

    private final CodeTypes code;

    /**
     * Creates the reader.
     *
     * @param code own types and class path
     */
    DatabaseAccess(final CodeTypes code) {
        this.code = code;
    }

    /**
     * Reads the access of the application.
     *
     * @param entries analysed entries, folders or archives, searched for XML mappers
     * @return the access; empty if the application accesses no database
     */
    Optional<DatabaseUse> read(final List<Path> entries) {
        final Map<Access, Set<TypeRef>> found = new java.util.EnumMap<>(Access.class);
        final Set<String> xmlMappers = xmlMappers(entries);
        for (final TypeDescription type : code.types().values()) {
            access(type, xmlMappers).ifPresent(access -> found.computeIfAbsent(access, key -> new TreeSet<>())
                .add(TypeRef.of(type.getName())));
        }
        if (found.isEmpty()) {
            return Optional.empty();
        }
        final List<TypeRef> evidence = new ArrayList<>();
        found.values().forEach(types -> types.stream().limit(EVIDENCE).forEach(evidence::add));
        return Optional.of(new DatabaseUse(new TreeSet<>(found.keySet()), evidence));
    }

    private Optional<Access> access(final TypeDescription type, final Set<String> xmlMappers) {
        if (FrameworkCatalog.ENTITIES.stream().anyMatch(name -> AdapterTypes.annotation(type, name).isPresent())) {
            return Optional.of(Access.JPA);
        }
        if (AdapterTypes.annotation(type, FrameworkCatalog.REPOSITORY_DEFINITION).isPresent()) {
            return Optional.of(Access.SPRING_DATA);
        }
        if (type.isInterface() && (AdapterTypes.annotation(type, FrameworkCatalog.MYBATIS_MAPPER).isPresent()
            || xmlMappers.contains(type.getName()) || statements(type))) {
            return Optional.of(Access.MYBATIS);
        }
        for (final String supertype : code.allSupertypes(type)) {
            for (final Map.Entry<String, Access> repository : FrameworkCatalog.REPOSITORIES.entrySet()) {
                if (supertype.startsWith(repository.getKey())) {
                    return Optional.of(repository.getValue());
                }
            }
            if (supertype.startsWith("org.springframework.data.") && supertype.endsWith("Repository")) {
                return Optional.of(Access.SPRING_DATA);
            }
        }
        return Optional.empty();
    }

    /**
     * Whether an interface declares statements with MyBatis annotations.
     */
    private static boolean statements(final TypeDescription type) {
        try {
            for (final MethodDescription method : type.getDeclaredMethods()) {
                final boolean statement = method.getDeclaredAnnotations().stream()
                    .map(annotation -> annotation.getAnnotationType().getName())
                    .anyMatch(name -> name.startsWith(FrameworkCatalog.MYBATIS_ANNOTATIONS) && FrameworkCatalog
                        .MYBATIS_STATEMENTS.contains(name.substring(FrameworkCatalog.MYBATIS_ANNOTATIONS.length())));
                if (statement) {
                    return true;
                }
            }
        } catch (final IllegalStateException e) {
            // Annotations outside the class path.
        }
        return false;
    }

    /**
     * Namespaces of the XML mappers of MyBatis among the resources of the analysed entries.
     */
    private static Set<String> xmlMappers(final List<Path> entries) {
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
