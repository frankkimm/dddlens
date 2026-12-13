package de.kimmlingen.dddlens.adapter.in.web;

import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.ViewQuery;
import io.javalin.http.Context;
import io.javalin.http.NotFoundResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Serves the images and pages of the last full run, so that a view can lead to them. Only files with the kinds of
 * documentation dddlens writes are served, and only from the folder of the open workspace and from the output folders
 * its file names, which may lie outside of it.
 */
final class WorkspaceFiles {

    /** Stands for {@code ..} in the address of a file in an output folder outside the folder of the workspace. */
    static final String UP = "@up";

    // js and txt for the scripts the diagram pages load from assets and their licence texts
    private static final Map<String, String> TYPES = Map.ofEntries(Map.entry("svg", "image/svg+xml"),
        Map.entry("html", "text/html; charset=utf-8"), Map.entry("md", "text/markdown; charset=utf-8"),
        Map.entry("png", "image/png"), Map.entry("puml", "text/plain; charset=utf-8"),
        Map.entry("nomnoml", "text/plain; charset=utf-8"), Map.entry("adoc", "text/plain; charset=utf-8"),
        Map.entry("json", "application/json"), Map.entry("log", "text/plain; charset=utf-8"),
        // the licences next to the scripts stay files only: other text files of the outputs are not served
        Map.entry("js", "text/javascript; charset=utf-8"));

    private final UiUseCases useCases;

    /**
     * Creates the handler.
     *
     * @param useCases the use cases, to find the folder of the open workspace
     */
    WorkspaceFiles(final UiUseCases useCases) {
        this.useCases = Objects.requireNonNull(useCases, "useCases");
    }

    /**
     * Serves a file; the path follows {@code /api/files/}.
     *
     * @param ctx the request
     * @throws IOException if the file cannot be read
     */
    void serve(final Context ctx) throws IOException {
        final View.Status status = (View.Status) useCases.loadView().execute(new ViewQuery.Status());
        if (!status.open()) {
            throw new NotFoundResponse("No workspace is open");
        }
        final Path base = Path.of(status.file()).toAbsolutePath().normalize().getParent();
        final String relative = ctx.path().substring("/api/files/".length());
        final Path file = base.resolve(fromUrl(relative)).normalize();
        final String name = file.getFileName() == null ? "" : file.getFileName().toString();
        final String extension = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1)
            .toLowerCase(Locale.ROOT) : "";
        final boolean shown = status.outputs().stream().map(Path::of).anyMatch(file::startsWith)
            || file.startsWith(base);
        if (!shown || !TYPES.containsKey(extension) || !Files.isRegularFile(file)) {
            throw new NotFoundResponse("No such file: " + relative);
        }
        ctx.contentType(TYPES.get(extension));
        try (InputStream in = Files.newInputStream(file)) {
            ctx.result(in.readAllBytes());
        }
    }

    /**
     * The path of a file relative to the folder of the workspace from its path in the address: a browser drops
     * {@code ..} from an address, so the web UI writes {@value #UP} for it.
     *
     * @param relative the path following {@code /api/files/}
     * @return the path with {@code ..} again
     */
    static String fromUrl(final String relative) {
        return Arrays.stream(relative.split("/", -1)).map(segment -> UP.equals(segment) ? ".." : segment)
            .collect(Collectors.joining("/"));
    }
}
