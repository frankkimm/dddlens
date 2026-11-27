package ch.braincell.viz;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;

/**
 * Graphviz for PlantUML, compiled to WebAssembly (viz.js) and run by GraalJS and GraalWasm. PlantUML loads this class
 * by its name when {@code GRAPHVIZ_DOT} is {@code vizjs} and calls {@link #create()} and {@link #execute(String)};
 * PlantUML itself stays unchanged.
 */
public final class VizJS {

    private static final String POM = "/META-INF/maven/org.mvnpm.at.viz-js/viz/pom.properties";

    private static final String SHIM = "/de/kimmlingen/dddlens/adapter/out/renderer/plantuml/viz-shim.js";

    private static final long START_TIMEOUT_NANOS = 60_000_000_000L;

    private static VizJS instance;

    private final Context context;

    private final Value render;

    private VizJS() {
        context = Context.newBuilder("js", "wasm").option("engine.WarnInterpreterOnly", "false")
            .option("js.webassembly", "true").allowExperimentalOptions(true).allowPolyglotAccess(PolyglotAccess.ALL)
            .build();
        eval(SHIM);
        eval("/META-INF/resources/_static/at/viz-js/viz/" + version() + "/dist/viz-global.js");
        context.eval("js", "var vizState = 'pending', vizInstance = null;"
            + "Viz.instance().then(v => { vizInstance = v; vizState = 'ok'; }, e => vizState = 'error: ' + e);");
        final long deadline = System.nanoTime() + START_TIMEOUT_NANOS;
        String state = "pending";
        while ("pending".equals(state) && System.nanoTime() < deadline) {
            context.eval("js", "0");
            state = context.eval("js", "vizState").asString();
        }
        if (!"ok".equals(state)) {
            throw new IllegalStateException("Graphviz (viz.js) did not start: " + state);
        }
        render = context.eval("js", "(dot) => vizInstance.renderString(dot, { format: 'svg' })");
    }

    /**
     * Returns the engine, started once per class loader; PlantUML asks for it for every diagram.
     *
     * @return the engine
     */
    public static synchronized VizJS create() {
        if (instance == null) {
            instance = new VizJS();
        }
        return instance;
    }

    /**
     * Lays out a graph.
     *
     * @param dot the graph in the dot language
     * @return the SVG
     */
    public synchronized String execute(final String dot) {
        return render.execute(dot).asString();
    }

    /** Version of viz.js on the class path; its scripts lie in a folder named after it. */
    private static String version() {
        try (InputStream in = VizJS.class.getResourceAsStream(POM)) {
            if (in == null) {
                throw new IllegalStateException("viz.js is not on the class path");
            }
            final Properties properties = new Properties();
            properties.load(in);
            return properties.getProperty("version");
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void eval(final String resource) {
        try (InputStream in = VizJS.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing script " + resource);
            }
            context.eval(Source.newBuilder("js", new String(in.readAllBytes(), StandardCharsets.UTF_8), resource)
                .build());
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
