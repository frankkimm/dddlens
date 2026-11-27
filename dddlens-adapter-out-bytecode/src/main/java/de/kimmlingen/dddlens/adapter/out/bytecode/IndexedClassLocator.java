package de.kimmlingen.dddlens.adapter.out.bytecode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import net.bytebuddy.dynamic.ClassFileLocator;

/**
 * Locates class files in class directories and archives without opening every archive.
 *
 * <p>Opening a file is expensive on some systems, e.g. where a virus scanner inspects every file that is opened, and a
 * class path has hundreds of archives. The names of the classes of an archive are therefore read once per JVM and kept
 * with its size and time of change; the archive is closed again. A lookup opens only the archive that holds the class,
 * once per locator, and the locator closes it. Class files of directories are kept with their size and time of change,
 * so that the readers of one run do not open them again. Nothing stays open beyond the locator, so that builds may
 * replace the archives and classes at any time; a changed file is read again.
 */
final class IndexedClassLocator implements ClassFileLocator {

    private static final String SUFFIX = ".class";

    /** Upper limit of the kept class files of directories, in bytes. */
    private static final long CACHE_LIMIT = 64L * 1024 * 1024;

    private static final Map<Path, ArchiveIndex> ARCHIVES = new ConcurrentHashMap<>();

    private static final Map<Path, ClassBytes> CLASSES = new ConcurrentHashMap<>();

    private static final AtomicLong CACHED_BYTES = new AtomicLong();

    private final List<Path> entries;

    private final Map<Path, JarFile> opened = new LinkedHashMap<>();

    /** Per entry: {@code null} for a directory, otherwise the class files of the archive, looked up once. */
    private final Map<Path, Set<String>> known = new LinkedHashMap<>();

    /**
     * Creates the locator.
     *
     * @param entries class directories and archives in the order they are searched
     */
    IndexedClassLocator(final List<Path> entries) {
        this.entries = List.copyOf(entries);
    }

    @Override
    public Resolution locate(final String name) throws IOException {
        final String path = name.replace('.', '/') + SUFFIX;
        for (final Path entry : entries) {
            final Set<String> classes = classesOf(entry);
            final byte[] bytes = classes == null ? fromDirectory(entry, path)
                : classes.contains(path) ? fromArchive(entry, path) : null;
            if (bytes != null) {
                return new Resolution.Explicit(bytes);
            }
        }
        return new Resolution.Illegal(name);
    }

    private static byte[] fromDirectory(final Path directory, final String path) throws IOException {
        final Path file = directory.resolve(path);
        final BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(file, BasicFileAttributes.class);
        } catch (final NoSuchFileException e) {
            return null;
        }
        if (!attributes.isRegularFile()) {
            return null;
        }
        final ClassBytes kept = CLASSES.get(file);
        final long modified = attributes.lastModifiedTime().toMillis();
        if (kept != null && kept.size() == attributes.size() && kept.modified() == modified) {
            return kept.bytes();
        }
        final byte[] bytes = Files.readAllBytes(file);
        if (CACHED_BYTES.addAndGet(bytes.length) > CACHE_LIMIT) {
            CLASSES.clear();
            CACHED_BYTES.set(bytes.length);
        }
        CLASSES.put(file, new ClassBytes(attributes.size(), modified, bytes));
        return bytes;
    }

    /** The class files of an archive, or {@code null} for a directory; looked up once per locator. */
    private Set<String> classesOf(final Path entry) throws IOException {
        if (known.containsKey(entry)) {
            return known.get(entry);
        }
        final Set<String> classes = Files.isDirectory(entry) ? null
            : Files.isRegularFile(entry) ? index(entry) : Set.of();
        known.put(entry, classes);
        return classes;
    }

    private byte[] fromArchive(final Path archive, final String path) throws IOException {
        JarFile jar = opened.get(archive);
        if (jar == null) {
            jar = new JarFile(archive.toFile(), false);
            opened.put(archive, jar);
        }
        final ZipEntry entry = jar.getEntry(path);
        if (entry == null) {
            return null;
        }
        try (InputStream in = jar.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    /**
     * Returns the names of the class files of an archive, read once while the archive is unchanged.
     *
     * @param archive the archive
     * @return the paths of its class files; empty for a file that is not a readable archive
     * @throws IOException if the archive cannot be read
     */
    static Set<String> index(final Path archive) throws IOException {
        final Path key = archive.toAbsolutePath().normalize();
        final BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(key, BasicFileAttributes.class);
        } catch (final NoSuchFileException e) {
            return Set.of();
        }
        final long modified = attributes.lastModifiedTime().toMillis();
        final ArchiveIndex kept = ARCHIVES.get(key);
        if (kept != null && kept.size() == attributes.size() && kept.modified() == modified) {
            return kept.classes();
        }
        final Set<String> classes = new HashSet<>();
        try (JarFile jar = new JarFile(key.toFile(), false)) {
            jar.stream().map(ZipEntry::getName).filter(name -> name.endsWith(SUFFIX)).forEach(classes::add);
        }
        final ArchiveIndex index = new ArchiveIndex(attributes.size(), modified, Set.copyOf(classes));
        ARCHIVES.put(key, index);
        return index.classes();
    }

    @Override
    public void close() throws IOException {
        final List<IOException> failures = new ArrayList<>();
        for (final JarFile jar : opened.values()) {
            try {
                jar.close();
            } catch (final IOException e) {
                failures.add(e);
            }
        }
        opened.clear();
        if (!failures.isEmpty()) {
            throw failures.getFirst();
        }
    }

    /** The class files of an archive with the state of the archive they were read from. */
    private record ArchiveIndex(long size, long modified, Set<String> classes) {
    }

    /** A class file of a directory with the state it was read in. */
    private record ClassBytes(long size, long modified, byte[] bytes) {
    }
}
