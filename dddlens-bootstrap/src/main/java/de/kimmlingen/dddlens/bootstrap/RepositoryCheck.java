package de.kimmlingen.dddlens.bootstrap;

import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ArtifactResolutionPort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks that a Maven repository holds everything dddlens loads on demand, without network access: the modules
 * (e.g. for deliveries), the renderers of the images and the native libraries per platform. The image of the web
 * UI runs it while it is built, so that an image for an isolated network is complete or not built at all.
 *
 * <pre>
 * java -cp &lt;class path of the command line&gt; de.kimmlingen.dddlens.bootstrap.RepositoryCheck &lt;repository&gt; &lt;list&gt;
 * </pre>
 *
 * <p>
 * The class path is the one the start artifact remembers after {@code java -jar dddlens-<version>.jar --prepare}
 * (in the image) or the one of the Maven build (module {@code dddlens-image}).
 * </p>
 *
 * <p>
 * The list names one coordinate {@code group:artifact:version} per line; empty lines and lines starting with
 * {@code #} are skipped. Each coordinate is resolved with its dependencies the way a run resolves it, offline and
 * only from the given repository. Exit code {@code 0} if all resolve, {@code 1} if one does not, {@code 2} on
 * invalid arguments.
 * </p>
 */
public final class RepositoryCheck {

    private RepositoryCheck() {
    }

    /**
     * Runs the check.
     *
     * @param args repository and list of coordinates
     * @throws IOException if the list or the settings cannot be read or written
     */
    public static void main(final String[] args) throws IOException {
        System.exit(run(args, new MimaArtifactResolutionAdapter(), System.out, System.err));
    }

    /**
     * Runs the check with a given resolution.
     *
     * @param args       repository and list of coordinates
     * @param resolution resolution of coordinates
     * @param out        receives a line per resolved coordinate
     * @param err        receives the reason of a failure
     * @return the exit code
     * @throws IOException if the list or the settings cannot be read or written
     */
    static int run(final String[] args, final ArtifactResolutionPort resolution, final PrintStream out,
            final PrintStream err) throws IOException {
        if (args.length != 2) {
            err.println("usage: RepositoryCheck <repository> <list of coordinates>");
            return 2;
        }
        final Path repository = Path.of(args[0]).toAbsolutePath();
        final List<ArtifactCoordinate> coordinates = new ArrayList<>();
        for (final String line : Files.readAllLines(Path.of(args[1]), StandardCharsets.UTF_8)) {
            final String text = line.strip();
            if (!text.isEmpty() && !text.startsWith("#")) {
                coordinates.add(ArtifactCoordinate.parse(text));
            }
        }
        // offline: the settings of the user play no part, nothing is fetched
        final Path settings = Files.createTempFile("dddlens-repository-check-", ".xml");
        try {
            Files.writeString(settings, "<settings><offline>true</offline></settings>\n", StandardCharsets.UTF_8);
            final RepositorySettings offline = new RepositorySettings(repository, settings);
            int failed = 0;
            for (final ArtifactCoordinate coordinate : coordinates) {
                try {
                    final AnalysisInput input = resolution.resolve(List.of(coordinate), List.of(), offline);
                    final int artifacts = input.analysisEntries().size() + input.classpath().size();
                    out.println("ok " + coordinate + " (" + artifacts + " artifacts)");
                } catch (final DddlensException e) {
                    failed++;
                    err.println("missing " + coordinate + ": " + e.getMessage());
                }
            }
            if (failed > 0) {
                err.println(failed + " of " + coordinates.size() + " coordinates cannot be resolved from "
                    + repository + " without network access");
                return 1;
            }
            out.println("all " + coordinates.size() + " coordinates resolve from " + repository);
            return 0;
        } finally {
            Files.deleteIfExists(settings);
        }
    }
}
