package de.kimmlingen.dddlens.adapter.out.renderer.bpmn;

import de.kimmlingen.dddlens.application.diagrams.model.ImageRequest;
import de.kimmlingen.dddlens.application.diagrams.model.RenderedImage;
import de.kimmlingen.dddlens.application.diagrams.port.out.ImageRenderPort;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSource;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.Engine;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;

/**
 * Renders BPMN models to SVG with the viewer of bpmn-js, run by GraalJS on a document of svgdom. Text is measured
 * with the bundled font Arimo, so the images are the same on every system. All models share one engine; each gets a
 * fresh context, so that nothing carries over from one model to the next. Below the drawing the image is extended by
 * a line with the bpmn.io logo as a link, as the licence of bpmn-js asks; it never covers the drawing.
 */
public class BpmnImageRenderAdapter implements ImageRenderPort {

    /** Version of bpmn-js contained in this renderer. */
    static final String BPMN_JS_VERSION = "18.33.1";

    /** Height of the line with the logo below the drawing. */
    static final int LOGO_LINE = 25;

    private static final int THREADS = 4;
    private static final int MAX_ROUNDS = 10_000;
    private static final String[] FONTS = {"Arimo-Regular.ttf", "Arimo-Bold.ttf"};
    private static final Pattern ROOT = Pattern.compile("<svg\\b[^>]*>");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");
    private static final String LOGO = "<a href=\"https://bpmn.io\" target=\"_blank\" rel=\"noopener\">"
        + "<title>Powered by bpmn.io</title><svg x=\"%s\" y=\"%s\" width=\"53\" height=\"21\" "
        + "viewBox=\"0 0 14.02 5.57\" color=\"#404040\"><path fill=\"currentColor\" d=\"M1.88.92v.14c0 .41-.13.68-.4.8"
        + ".33.14.46.44.46.86v.33c0 .61-.33.95-.95.95H0V0h.95c.65 0 .93.3.93.92zM.63.57v1.06h.24c.24 0 .38-.1.38-.43V.98"
        + "c0-.28-.1-.4-.32-.4zm0 1.63v1.22h.36c.2 0 .32-.1.32-.39v-.35c0-.37-.12-.48-.4-.48H.63zM4.18.99v.52c0 .64-.31"
        + ".98-.94.98h-.3V4h-.62V0h.92c.63 0 .94.35.94.99zM2.94.57v1.35h.3c.2 0 .3-.09.3-.37v-.6c0-.29-.1-.38-.3-.38h-.3z"
        + "m2.89 2.27L6.25 0h.88v4h-.6V1.12L6.1 3.99h-.6l-.46-2.82v2.82h-.55V0h.87zM8.14 1.1V4h-.56V0h.79L9 2.4V0h.56v4h"
        + "-.64zm2.49 2.29v.6h-.6v-.6zM12.12 1c0-.63.33-1 .95-1 .61 0 .95.37.95 1v2.04c0 .64-.34 1-.95 1-.62 0-.95-.37"
        + "-.95-1zm.62 2.08c0 .28.13.39.33.39s.32-.1.32-.4V.98c0-.29-.12-.4-.32-.4s-.33.11-.33.4z\"/><path "
        + "fill=\"currentColor\" d=\"M0 4.53h14.02v1.04H0zM11.08 0h.63v.62h-.63zm.63 4V1h-.63v2.98z\"/></svg></a>";

    /**
     * {@inheritDoc}.
     */
    @Override
    public String name() {
        return "bpmn";
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public ImageSource source() {
        return ImageSource.BPMN;
    }

    /**
     * {@inheritDoc}. Up to four models are rendered at the same time.
     */
    @Override
    public List<RenderedImage> render(final List<ImageRequest> requests, final ImageSettings settings) {
        final String version = settings.version("bpmn-js");
        if (version != null && !BPMN_JS_VERSION.equals(version)) {
            throw new IllegalStateException("this renderer contains bpmn-js " + BPMN_JS_VERSION + ", not " + version);
        }
        if (requests.isEmpty()) {
            return List.of();
        }
        final Source prelude = script("prelude.js", false);
        final Source bundle = script("bpmn-bundle.mjs", true);
        final List<byte[]> fonts = new ArrayList<>();
        for (final String font : FONTS) {
            fonts.add(bytes(font));
        }
        final AtomicInteger count = new AtomicInteger();
        final ExecutorService executor = Executors.newFixedThreadPool(Math.min(THREADS, requests.size()),
            runnable -> {
                final Thread thread = new Thread(runnable, "dddlens-bpmn-" + count.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            });
        try (Engine engine = Engine.newBuilder("js").option("engine.WarnInterpreterOnly", "false").build()) {
            final List<Future<RenderedImage>> futures = new ArrayList<>();
            for (final ImageRequest request : requests) {
                futures.add(executor.submit(() -> renderOne(engine, prelude, bundle, fonts, request)));
            }
            final long deadline = System.nanoTime() + settings.timeout().toNanos() * requests.size();
            final List<RenderedImage> images = new ArrayList<>();
            for (int index = 0; index < requests.size(); index++) {
                images.add(await(futures.get(index), requests.get(index), settings, deadline));
            }
            return images;
        } finally {
            executor.shutdownNow();
        }
    }

    private static RenderedImage await(final Future<RenderedImage> future, final ImageRequest request,
            final ImageSettings settings, final long deadline) {
        try {
            final long left = Math.max(settings.timeout().toNanos(), deadline - System.nanoTime());
            return future.get(left, TimeUnit.NANOSECONDS);
        } catch (final TimeoutException e) {
            future.cancel(true);
            return RenderedImage.failed(request.diagramId(), "time limit of " + settings.timeout().toSeconds()
                + " s exceeded");
        } catch (final ExecutionException e) {
            return RenderedImage.failed(request.diagramId(), String.valueOf(e.getCause()));
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return RenderedImage.failed(request.diagramId(), "interrupted");
        }
    }

    private static RenderedImage renderOne(final Engine engine, final Source prelude, final Source bundle,
            final List<byte[]> fonts, final ImageRequest request) {
        // only arrays of the host are visible, for handing in the fonts
        try (Context context = Context.newBuilder("js").engine(engine)
            .allowHostAccess(HostAccess.newBuilder().allowArrayAccess(true).build()).build()) {
            context.eval("js", "globalThis.__fonts = {};");
            final Value put = context.eval("js",
                "(name, bytes) => { globalThis.__fonts[name] = Uint8Array.from(bytes, (b) => b & 0xff); }");
            for (int index = 0; index < FONTS.length; index++) {
                put.execute(FONTS[index], fonts.get(index));
            }
            context.eval(prelude);
            context.eval(bundle);
            context.eval("js", "(xml) => { renderBpmn(xml).then((r) => { globalThis.__svg = r.svg; },"
                + " (e) => { globalThis.__error = String(e && e.message || e); }); }").execute(request.text());
            final Value bindings = context.getBindings("js");
            final Value drain = bindings.getMember("__drain");
            for (int round = 0; round < MAX_ROUNDS && missing(bindings, "__svg") && missing(bindings, "__error");
                round++) {
                if (Thread.currentThread().isInterrupted()) {
                    return RenderedImage.failed(request.diagramId(), "interrupted");
                }
                drain.execute();
            }
            if (!missing(bindings, "__error")) {
                return RenderedImage.failed(request.diagramId(), "bpmn-js cannot read the model: "
                    + bindings.getMember("__error").asString());
            }
            if (missing(bindings, "__svg")) {
                return RenderedImage.failed(request.diagramId(), "bpmn-js did not finish the image");
            }
            return RenderedImage.of(request.diagramId(), withLogo(bindings.getMember("__svg").asString()
                .replace("\r\n", "\n")));
        } catch (final PolyglotException e) {
            return RenderedImage.failed(request.diagramId(), "bpmn-js failed: " + e.getMessage());
        }
    }

    private static boolean missing(final Value bindings, final String name) {
        final Value value = bindings.getMember(name);
        return value == null || value.isNull();
    }

    /**
     * Extends the image by a line below the drawing and puts the bpmn.io logo as a link at its right end.
     *
     * @param svg the image of bpmn-js
     * @return the extended image; unchanged if its size cannot be read
     */
    static String withLogo(final String svg) {
        final Matcher root = ROOT.matcher(svg);
        if (!root.find()) {
            return svg;
        }
        final String tag = root.group();
        final double[] box = numbers(attribute(tag, "viewBox"), 4);
        final double[] height = numbers(attribute(tag, "height"), 1);
        if (box == null || height == null) {
            return svg;
        }
        final String extended = tag.replace("height=\"" + attribute(tag, "height") + "\"", "height=\""
            + number(height[0] + LOGO_LINE) + "\"").replace("viewBox=\"" + attribute(tag, "viewBox") + "\"",
                "viewBox=\"" + number(box[0]) + " " + number(box[1]) + " " + number(box[2]) + " "
                    + number(box[3] + LOGO_LINE) + "\"");
        final int end = svg.lastIndexOf("</svg>");
        final String logo = String.format(Locale.ROOT, LOGO, number(box[0] + box[2] - 53), number(box[1] + box[3] + 2));
        return svg.substring(0, root.start()) + extended + svg.substring(root.end(), end) + logo + svg.substring(end);
    }

    private static String attribute(final String tag, final String name) {
        final Matcher matcher = Pattern.compile("\\s" + name + "=\"([^\"]*)\"").matcher(tag);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static double[] numbers(final String text, final int count) {
        if (text == null) {
            return null;
        }
        final double[] values = new double[count];
        final Matcher matcher = NUMBER.matcher(text);
        for (int index = 0; index < count; index++) {
            if (!matcher.find()) {
                return null;
            }
            values[index] = Double.parseDouble(matcher.group());
        }
        return values;
    }

    private static String number(final double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.2f", value);
    }

    private static Source script(final String name, final boolean module) {
        try {
            final Source.Builder builder = Source.newBuilder("js", new String(bytes(name), StandardCharsets.UTF_8),
                name);
            return (module ? builder.mimeType("application/javascript+module") : builder).build();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] bytes(final String name) {
        try (InputStream in = BpmnImageRenderAdapter.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("missing resource " + name);
            }
            return in.readAllBytes();
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
