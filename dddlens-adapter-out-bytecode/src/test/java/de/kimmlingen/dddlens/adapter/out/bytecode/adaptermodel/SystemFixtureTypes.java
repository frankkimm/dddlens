package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture.WebFixtures;
import de.kimmlingen.dddlens.application.model.AnalysisInput;
import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.bytebuddy.description.type.TypeDescription;

/**
 * The fixture classes of the system interfaces as own types, read from the test classes with the test class path.
 */
final class SystemFixtureTypes {

    /** Package of the fixtures. */
    static final String BASE = "de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel.systemfixture";

    private SystemFixtureTypes() {
    }

    /**
     * Folder of the test classes.
     *
     * @return the folder
     */
    static Path testClasses() {
        try {
            return Path.of(WebFixtures.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (final URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Opens the fixtures.
     *
     * @return the types; the caller closes them
     */
    static CodeTypes open() {
        final List<Path> classpath = Arrays.stream(System.getProperty("java.class.path").split(File.pathSeparator))
            .map(Path::of).toList();
        return new CodeTypes(new AnalysisInput(List.of(testClasses()), classpath, null), BASE);
    }

    /**
     * Finds a fixture type.
     *
     * @param code  the types
     * @param fixture the class
     * @return its description
     */
    static TypeDescription type(final CodeTypes code, final Class<?> fixture) {
        return code.find(fixture.getName()).orElseThrow();
    }
}
