package de.kimmlingen.dddlens.adapter.out.maven.renderer;

import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.ServiceLoader;

/**
 * Entry of the JVM a renderer runs in. With the folder of a job as argument it runs that job: reads it, renders with
 * the renderer of the job found on the class path and writes the results next to the job. With {@value #SERVE} it
 * runs one job after the other: each line of the standard input names the folder of a job, and after the job a line
 * {@value #DONE} or {@value #FAILED} with the reason goes to the standard output; it ends with the end of the input,
 * i.e. when the JVM that started it ends. The renderers stay loaded between the jobs.
 */
public final class RendererMain {

    /** Argument for running one job after the other. */
    static final String SERVE = "--serve";

    /** Answer after a job whose results are written. */
    static final String DONE = "done";

    /** Answer after a job that failed, followed by the reason. */
    static final String FAILED = "failed";

    private RendererMain() {
    }

    /**
     * Runs a job, or one job after the other.
     *
     * @param args the folder of the job, or {@value #SERVE}
     * @throws Exception if the job cannot be read or the renderer is missing; the JVM ends with an error
     */
    public static void main(final String[] args) throws Exception {
        if (SERVE.equals(args[0])) {
            serve();
            return;
        }
        run(Path.of(args[0]), new HashMap<>());
    }

    private static void serve() throws Exception {
        // the answers own the standard output; anything a renderer prints goes to the log
        final PrintStream answers = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.setOut(System.err);
        final Map<String, ImageRenderPort> renderers = new HashMap<>();
        final BufferedReader jobs = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = jobs.readLine()) != null) {
            if (line.isBlank()) {
                continue;
            }
            try {
                run(Path.of(line.strip()), renderers);
                answers.println(DONE);
            } catch (final Exception | LinkageError e) {
                e.printStackTrace(System.err);
                answers.println(FAILED + " " + String.valueOf(e.getMessage()).replaceAll("\\s+", " "));
            }
        }
    }

    private static void run(final Path folder, final Map<String, ImageRenderPort> renderers) throws Exception {
        final RendererJob job = RendererJob.read(folder);
        final ImageRenderPort renderer = renderers.computeIfAbsent(job.renderer(),
            name -> find(name, RendererMain.class.getClassLoader()));
        RendererJob.writeResults(folder, renderer.render(job.requests(), job.settings()));
    }

    /**
     * Finds a renderer by name among the renderers a class loader sees.
     *
     * @param name   name of the renderer
     * @param loader the class loader
     * @return the renderer
     * @throws IllegalStateException if there is none of that name
     */
    static ImageRenderPort find(final String name, final ClassLoader loader) {
        for (final ImageRenderPort renderer : ServiceLoader.load(ImageRenderPort.class, loader)) {
            if (renderer.name().equals(name)) {
                return renderer;
            }
        }
        throw new IllegalStateException("no renderer " + name + " on the class path");
    }
}
