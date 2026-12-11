package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import net.bytebuddy.dynamic.ClassFileLocator;

/**
 * Locates class files in class directories and archives.
 */
public final class ClassFiles {

    private static final String SUFFIX = ".class";

    private ClassFiles() {
    }

    /**
     * Lists the binary names of all classes in the analysed entries with the entry they come from.
     *
     * @param entries class directories and archives
     * @return binary name to origin, sorted by name
     */
    public static Map<String, String> list(final List<Path> entries) {
        final Map<String, String> names = new TreeMap<>();
        for (final Path entry : entries) {
            // The full path tells the module of a class directory ("<module>/target/classes"), not only its name.
            final String origin = entry.toAbsolutePath().normalize().toString().replace('\\', '/');
            if (Files.isDirectory(entry)) {
                try (Stream<Path> files = Files.walk(entry)) {
                    files.filter(file -> file.toString().endsWith(SUFFIX))
                        .map(file -> toBinaryName(entry.relativize(file).toString()))
                        .filter(ClassFiles::isRegularType)
                        .forEach(name -> names.putIfAbsent(name, origin));
                } catch (final IOException e) {
                    throw unreadable(entry, e);
                }
            } else if (Files.isRegularFile(entry)) {
                try (JarFile jar = new JarFile(entry.toFile())) {
                    jar.stream().map(java.util.zip.ZipEntry::getName)
                        .filter(name -> name.endsWith(SUFFIX) && !name.startsWith("META-INF/"))
                        .map(ClassFiles::toBinaryName)
                        .filter(ClassFiles::isRegularType)
                        .forEach(name -> names.putIfAbsent(name, origin));
                } catch (final IOException e) {
                    throw unreadable(entry, e);
                }
            }
        }
        return names;
    }

    /**
     * Creates a locator over the analysed entries, the class path and the JDK.
     *
     * @param input class input
     * @return the locator; must be closed
     */
    public static ClassFileLocator locator(final AnalysisInput input) {
        final List<ClassFileLocator> locators = new ArrayList<>();
        // archives are opened only for the classes looked up in them, see IndexedClassLocator
        locators.add(new IndexedClassLocator(concat(input.analysisEntries(), input.classpath())));
        locators.add(ClassFileLocator.ForClassLoader.ofPlatformLoader());
        locators.add(ClassFileLocator.ForClassLoader.ofSystemLoader());
        locators.add(ClassFileLocator.ForClassLoader.of(ClassFiles.class.getClassLoader()));
        return new ClassFileLocator.Compound(locators);
    }

    private static List<Path> concat(final List<Path> first, final List<Path> second) {
        final List<Path> all = new ArrayList<>(first);
        all.addAll(second);
        return all;
    }

    private static String toBinaryName(final String path) {
        return path.substring(0, path.length() - SUFFIX.length()).replace('\\', '/').replace('/', '.');
    }

    private static boolean isRegularType(final String name) {
        return !name.endsWith("package-info") && !name.endsWith("module-info")
            && !name.matches(".*\\$\\d+.*");
    }

    private static DddlensException unreadable(final Path entry, final IOException e) {
        return new DddlensException(DddlensException.UNREADABLE_CLASSES, "Cannot read " + entry + ": "
            + e.getMessage(), e);
    }
}
