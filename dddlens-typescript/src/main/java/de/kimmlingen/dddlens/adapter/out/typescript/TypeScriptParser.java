package de.kimmlingen.dddlens.adapter.out.typescript;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.EnvironmentAccess;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotAccess;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.io.IOAccess;

/**
 * Reads TypeScript files with the TypeScript compiler as JavaScript in GraalJS and condenses each syntax tree into
 * facts (see {@code facts.js}). The JavaScript runs shut off: no access to host classes, files, network, processes,
 * threads or environment variables; it gets the texts of the files as strings and returns facts as a string. The
 * analysed code is never executed.
 */
public final class TypeScriptParser implements AutoCloseable {

    private static final String COMPILER = "/de/kimmlingen/dddlens/typescript/lib/typescript.js";
    private static final String FACTS = "/de/kimmlingen/dddlens/adapter/out/typescript/facts.js";

    private final ObjectMapper mapper = new ObjectMapper();
    private final Context context;
    private final Value extract;

    /**
     * Starts the JavaScript engine and loads the compiler; this takes a few seconds, so one parser reads all files of
     * a run.
     */
    public TypeScriptParser() {
        this.context = sandbox();
        try {
            context.eval(Source.newBuilder("js", resource(COMPILER), "typescript.js").build());
            this.extract = context.eval(Source.newBuilder("js", resource(FACTS), "facts.js").build());
        } catch (final IOException e) {
            context.close();
            throw new UncheckedIOException(e);
        } catch (final RuntimeException e) {
            context.close();
            throw e;
        }
    }

    /**
     * A context of GraalJS that may do nothing but compute: the settings deny everything a script could reach beyond
     * the strings it is given.
     *
     * @return the context
     */
    static Context sandbox() {
        return Context.newBuilder("js")
            .allowHostAccess(HostAccess.NONE)
            .allowHostClassLookup(name -> false)
            .allowIO(IOAccess.NONE)
            .allowCreateProcess(false)
            .allowCreateThread(false)
            .allowNativeAccess(false)
            .allowEnvironmentAccess(EnvironmentAccess.NONE)
            .allowPolyglotAccess(PolyglotAccess.NONE)
            .option("engine.WarnInterpreterOnly", "false")
            .option("js.console", "false")
            .build();
    }

    /**
     * Reads files.
     *
     * @param files the texts by path relative to the project, in the order to read them
     * @return the facts per file, in the same order; a file the compiler cannot read has an {@code error}
     */
    public List<JsonNode> parse(final Map<String, String> files) {
        Objects.requireNonNull(files, "files");
        final ArrayNode pairs = mapper.createArrayNode();
        files.forEach((name, text) -> pairs.addArray().add(name).add(text));
        final String result;
        synchronized (context) {
            result = extract.execute(pairs.toString()).asString();
        }
        try {
            final List<JsonNode> facts = new ArrayList<>();
            mapper.readTree(result).forEach(facts::add);
            return facts;
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Stops the JavaScript engine.
     */
    @Override
    public void close() {
        context.close();
    }

    private static String resource(final String path) throws IOException {
        try (InputStream in = TypeScriptParser.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("missing resource " + path + "; is dddlens-typescript-runtime on the class path?");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
