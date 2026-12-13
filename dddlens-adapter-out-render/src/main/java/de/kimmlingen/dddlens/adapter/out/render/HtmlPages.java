package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.adapter.out.render.picture.NomnomlWriter;
import de.kimmlingen.dddlens.application.diagrams.model.PageEntry;
import de.kimmlingen.dddlens.application.diagrams.model.PageTexts;
import de.kimmlingen.dddlens.application.error.DddlensException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Stand-alone HTML pages that render embedded nomnoml text in the browser, and the overview page.
 *
 * <p>
 * The pages load {@code nomnoml} and {@code graphre} in fixed versions from the folder {@code assets} next to the
 * overview page, which {@link #writeAssets(Path)} fills; viewing them needs no internet access. The licence texts of
 * both lie next to the scripts.
 * </p>
 */
final class HtmlPages {

    /** Folder of the scripts next to the overview page. */
    static final String ASSETS = "assets";

    /** The scripts the diagram pages load and their licence texts, as resources of this class. */
    private static final List<String> ASSET_FILES = List.of("graphre-0.1.3.js", "graphre-LICENSE.txt",
        "nomnoml-1.7.0.js", "nomnoml-LICENSE.txt");

    private static final String PAGE = """
        <!doctype html>
        <html lang="%5$s">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>%1$s</title>
        <style>
          body { margin: 0; font-family: Helvetica, Arial, sans-serif; background: #ffffff; color: #222222; }
          header { padding: 12px 16px; border-bottom: 1px solid #dddddd; }
          header a { font-size: 14px; color: #0b5cad; }
          h1 { font-size: 18px; margin: 0; }
          #diagram { padding: 16px; overflow: auto; }
          #diagram svg { max-width: none; }
        </style>
        </head>
        <body>
        <header><h1>%1$s</h1><a href="%3$s">%4$s</a>%9$s</header>
        <div id="diagram">%6$s</div>
        %8$s<script type="text/plain" id="source">%2$s</script>
        <script src="%11$sgraphre-0.1.3.js"></script>
        <script src="%11$snomnoml-1.7.0.js"></script>
        <script>
          var source = document.getElementById('source').textContent;
          try {
            document.getElementById('diagram').innerHTML = nomnoml.renderSvg(source);%10$s
          } catch (e) {
            document.getElementById('diagram').textContent = '%7$s ' + e;
          }
        </script>
        </body>
        </html>
        """;

    private static final String INDEX = """
        <!doctype html>
        <html lang="%3$s">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>%1$s</title>
        <style>
          body { margin: 0; padding: 16px; font-family: Helvetica, Arial, sans-serif; color: #222222; }
          h1 { font-size: 20px; }
          h2 { font-size: 16px; margin-top: 24px; }
          li { margin: 6px 0; }
          a { color: #0b5cad; }
        </style>
        </head>
        <body>
        <h1>%1$s</h1>
        %2$s
        </body>
        </html>
        """;

    private static final String SWITCH = """
        <script>
          document.querySelectorAll('input[name="rendering"]').forEach(function (choice) {
            choice.addEventListener('change', function () {
              document.querySelectorAll('[data-alternative]').forEach(function (element) {
                var path = element.getAttribute('data-' + choice.value);
                element.setAttribute(element.tagName === 'IMG' ? 'src' : 'href', path);
              });
            });
          });
        </script>
        """;

    private static final String IMAGES = """
        <!doctype html>
        <html lang="%3$s">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>%1$s</title>
        <style>
          body { margin: 0; padding: 16px; font-family: Helvetica, Arial, sans-serif; color: #222222; }
          h1 { font-size: 20px; }
          h2 { font-size: 16px; margin-top: 32px; }
          h3 { font-size: 14px; margin-top: 24px; }
          a { color: #0b5cad; }
          .switch label { margin-right: 12px; }
          .figure { overflow: auto; }
          .figure img { max-width: none; border: 1px solid #dddddd; }
        </style>
        </head>
        <body>
        <h1>%1$s</h1>
        %2$s
        """ + SWITCH + """
        </body>
        </html>
        """;

    private static final String DOCUMENT = """
        <!doctype html>
        <html lang="%3$s">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>%1$s</title>
        <style>
          body { margin: 0; padding: 16px; font-family: Helvetica, Arial, sans-serif; color: #222222; }
          h1 { font-size: 20px; }
          h2 { font-size: 16px; margin-top: 24px; }
          table { border-collapse: collapse; }
          th, td { text-align: left; vertical-align: top; padding: 4px 12px 4px 0; border-bottom: 1px solid #dddddd; }
          td.error { color: #b00020; }
          code { font-size: 13px; }
          .figure { overflow: auto; }
          .figure img { max-width: none; border: 1px solid #dddddd; }
          .switch label { margin-right: 12px; }
          ul { margin: 0; padding-left: 18px; }
          a { color: #0b5cad; }
        </style>
        </head>
        <body>
        <h1>%1$s</h1>
        %2$s
        </body>
        </html>
        """;

    private static final String WORKSPACE = """
        <!doctype html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>%1$s</title>
        <style>
          body { margin: 0; padding: 16px; font-family: Helvetica, Arial, sans-serif; color: #222222; }
          h1 { font-size: 20px; }
          table { border-collapse: collapse; }
          th, td { text-align: left; vertical-align: top; padding: 6px 12px 6px 0; border-bottom: 1px solid #dddddd; }
          td.failed { color: #b00020; }
          a { color: #0b5cad; margin-right: 12px; }
        </style>
        </head>
        <body>
        <h1>%1$s</h1>
        %3$s<table>
        <tr><th>Application</th><th>Result</th><th>Outputs</th></tr>
        %2$s
        </table>
        </body>
        </html>
        """;

    private HtmlPages() {
    }

    /**
     * Renders a document page with a heading and given HTML content, e.g. the report of the system overview.
     *
     * @param title    page title, also the heading
     * @param body     HTML content below the heading
     * @param language page language
     * @return the HTML text
     */
    static String document(final String title, final String body, final String language) {
        return DOCUMENT.formatted(escapeHtml(title), body, language);
    }

    /**
     * One row of the workspace page.
     *
     * @param application name of the application
     * @param result      outcome as text
     * @param failed      {@code true} to mark the outcome as failure
     * @param links       relative link to label, in order
     */
    record WorkspaceRow(String application, String result, boolean failed, List<Map.Entry<String, String>> links) {
    }

    /**
     * Renders the entry page of a workspace run: one table row per application.
     *
     * @param title page title
     * @param rows  rows in order
     * @return the HTML text
     */
    static String workspace(final String title, final List<WorkspaceRow> rows) {
        return workspace(title, "", rows);
    }

    /**
     * Renders the entry page of a workspace run with a paragraph above the table, e.g. on the system overview.
     *
     * @param title page title
     * @param intro HTML text above the table; empty for none
     * @param rows  rows in order
     * @return the HTML text
     */
    static String workspace(final String title, final String intro, final List<WorkspaceRow> rows) {
        return workspaceLines(title, intro, rows.stream().map(HtmlPages::workspaceRow).toList());
    }

    /**
     * Renders the entry page of a workspace run from rows already rendered, e.g. kept from the page of an earlier run.
     *
     * @param title page title
     * @param intro HTML text above the table; empty for none
     * @param rows  the rendered rows in order, each a {@code <tr>} line
     * @return the HTML text
     */
    static String workspaceLines(final String title, final String intro, final List<String> rows) {
        return WORKSPACE.formatted(escapeHtml(title), String.join("\n", rows), intro);
    }

    /**
     * Renders one row of the entry page of a workspace run.
     *
     * @param row the row
     * @return the {@code <tr>} line
     */
    static String workspaceRow(final WorkspaceRow row) {
        return "<tr><td>" + escapeHtml(row.application()) + "</td><td"
            + (row.failed() ? " class=\"failed\"" : "") + ">" + escapeHtml(row.result()) + "</td><td>"
            + row.links().stream()
                .map(link -> "<a href=\"" + escapeHtml(link.getKey()) + "\">" + escapeHtml(link.getValue())
                    + "</a>")
                .collect(Collectors.joining(""))
            + "</td></tr>";
    }

    /**
     * Renders a diagram page.
     *
     * @param nomnoml   nomnoml source
     * @param title     page title
     * @param indexLink relative link to the overview page
     * @param backLabel text of the link
     * @param loading   text shown while rendering
     * @param failed    text shown before a rendering error
     * @param language  page language
     * @return the HTML text
     */
    static String page(final String nomnoml, final String title, final String indexLink, final String backLabel,
            final String loading, final String failed, final String language) {
        return page(nomnoml, title, indexLink, backLabel, loading, failed, language, null, Map.of());
    }

    /**
     * Renders a diagram page with a link to the PlantUML form of the diagram and boxes that lead to other pages.
     *
     * @param nomnoml   nomnoml source
     * @param title     page title
     * @param indexLink relative link to the overview page
     * @param backLabel text of the link
     * @param loading   text shown while rendering
     * @param failed    text shown before a rendering error
     * @param language  page language
     * @param plantUml  relative link to the PlantUML form; {@code null} for none
     * @param links     per text of a box the relative link it leads to; empty for none
     * @return the HTML text
     */
    static String page(final String nomnoml, final String title, final String indexLink, final String backLabel,
            final String loading, final String failed, final String language, final String plantUml,
            final Map<String, String> links) {
        // the link leads to the image from PlantUML if the run rendered one, otherwise to the PlantUML text
        final String image = plantUml == null ? null : plantUml.replaceFirst("\\.puml$", ".plantuml.svg");
        final String other = plantUml == null ? "" : " · <a id=\"plantuml\" href=\"" + escapeHtml(plantUml)
            + "\" data-image=\"" + escapeHtml(image) + "\">PlantUML</a><script>(function () {"
            + " var link = document.getElementById('plantuml');"
            + " fetch(link.dataset.image, { method: 'HEAD' }).then(function (response) {"
            + " if (response.ok) { link.href = link.dataset.image; } }).catch(function () {}); })();</script>";
        final String linking = links.isEmpty() ? "" : "\n    var links = " + json(links) + ";\n"
            + "    document.querySelectorAll('#diagram svg text').forEach(function (text) {\n"
            // the mark of layer and module in front of a name, e.g. "⟦d:dom⟧ ", is no part of it
            + "      var target = links[text.textContent.replace(/^\\u27E6[^\\u27E7]*\\u27E7\\s*/, '').trim()];\n"
            + "      if (target) {\n"
            + "        text.setAttribute('fill', '#0b5cad');\n"
            + "        text.style.cursor = 'pointer';\n"
            + "        text.style.textDecoration = 'underline';\n"
            + "        text.addEventListener('click', function () { window.location.href = target; });\n"
            + "      }\n"
            + "    });";
        return PAGE.formatted(escapeHtml(title), escapeScript(nomnoml), escapeHtml(indexLink), escapeHtml(backLabel),
            language, escapeHtml(loading), failed.replace("'", "\\'"), footer(nomnoml), other, linking,
            escapeHtml(indexLink.substring(0, indexLink.lastIndexOf('/') + 1) + ASSETS + "/"));
    }

    /**
     * Writes the scripts the diagram pages load, with their licence texts, into the folder {@code assets} of a
     * directory of outputs, next to its overview page.
     *
     * @param directory the directory of the outputs
     * @return the written files
     * @throws DddlensException if a file cannot be written
     */
    static List<Path> writeAssets(final Path directory) {
        final Path folder = directory.resolve(ASSETS);
        final List<Path> written = new ArrayList<>();
        for (final String name : ASSET_FILES) {
            try (InputStream in = HtmlPages.class.getResourceAsStream(ASSETS + "/" + name)) {
                if (in == null) {
                    throw new DddlensException(DddlensException.OUTPUT_FAILED, "The script " + name
                        + " is missing from dddlens");
                }
                Files.createDirectories(folder);
                Files.write(folder.resolve(name), in.readAllBytes());
                written.add(folder.resolve(name));
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + folder.resolve(name),
                    e);
            }
        }
        return written;
    }

    /** A map of texts as JSON object, safe inside a script element. */
    private static String json(final Map<String, String> values) {
        return values.entrySet().stream().map(entry -> jsonText(entry.getKey()) + ": " + jsonText(entry.getValue()))
            .collect(Collectors.joining(", ", "{", "}"));
    }

    private static String jsonText(final String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c") + "\"";
    }

    /**
     * Returns the footer of a diagram page: the versions from the comment line at the start of the nomnoml source,
     * small and right-aligned below the diagram.
     *
     * @param nomnoml nomnoml source
     * @return the footer element with a line break, empty without versions
     */
    private static String footer(final String nomnoml) {
        if (!nomnoml.startsWith(NomnomlWriter.FOOTER_COMMENT)) {
            return "";
        }
        final String text = nomnoml.lines().findFirst().orElse("").substring(NomnomlWriter.FOOTER_COMMENT.length());
        return "<footer style=\"padding: 0 16px 12px; text-align: right; font-size: 11px; color: #777777;\">"
            + escapeHtml(text) + "</footer>\n";
    }

    /**
     * Renders the overview page.
     *
     * @param title    page title
     * @param sections section title to entries (link, label), in order
     * @param language page language
     * @return the HTML text
     */
    static String index(final String title, final Map<String, List<Map.Entry<String, String>>> sections,
            final String language) {
        return index(title, sections, language, null, null);
    }

    /**
     * Renders the overview page with a link to the page with the images of all diagrams.
     *
     * @param title     page title
     * @param sections  section title to entries (link, label), in order
     * @param language  page language
     * @param pageLink  relative link to the page with the images, {@code null} for none
     * @param pageLabel text of that link
     * @return the HTML text
     */
    static String index(final String title, final Map<String, List<Map.Entry<String, String>>> sections,
            final String language, final String pageLink, final String pageLabel) {
        return index(title, sections, language, pageLink, pageLabel, Map.of());
    }

    /**
     * Renders the overview page with a link to the page with the images and further links below the title.
     *
     * @param title     page title
     * @param sections  section title to entries (link, label), in order
     * @param language  page language
     * @param pageLink  relative link to the page with the images, {@code null} for none
     * @param pageLabel text of that link
     * @param links     text to relative path of the further links, in order
     * @return the HTML text
     */
    static String index(final String title, final Map<String, List<Map.Entry<String, String>>> sections,
            final String language, final String pageLink, final String pageLabel, final Map<String, String> links) {
        final StringBuilder further = new StringBuilder();
        links.forEach((text, target) -> further.append("<p><a href=\"").append(escapeHtml(target)).append("\">")
            .append(escapeHtml(text)).append("</a></p>\n"));
        final String images = further + (pageLink == null ? ""
            : "<p><a href=\"" + escapeHtml(pageLink) + "\">" + escapeHtml(pageLabel) + "</a></p>\n");
        final String content = sections.entrySet().stream()
            .map(section -> "<h2>" + escapeHtml(section.getKey()) + "</h2>\n<ul>\n"
                + section.getValue().stream()
                    .map(entry -> "<li><a href=\"" + escapeHtml(entry.getKey()) + "\">" + escapeHtml(entry.getValue())
                        + "</a></li>")
                    .collect(Collectors.joining("\n"))
                + "\n</ul>")
            .collect(Collectors.joining("\n"));
        return INDEX.formatted(escapeHtml(title), images + content, language);
    }

    /**
     * Renders the images page: title, line below it, link back to the overview, the switch between the text forms
     * (only when some diagram has an image of the other form), a table of contents and one image per diagram.
     *
     * @param title    page title
     * @param subtitle line below the title, empty for none
     * @param texts    fixed texts of the page
     * @param entries  the diagrams in the order of the page
     * @return the HTML text
     */
    static String images(final String title, final String subtitle, final PageTexts texts,
            final List<PageEntry> entries) {
        final StringBuilder body = new StringBuilder();
        if (!subtitle.isEmpty()) {
            body.append("<p>").append(escapeHtml(subtitle)).append("</p>\n");
        }
        if (!texts.links().isEmpty()) {
            body.append("<p>").append(texts.links().entrySet().stream()
                .map(link -> "<a href=\"" + escapeHtml(link.getValue()) + "\">" + escapeHtml(link.getKey()) + "</a>")
                .collect(Collectors.joining(" · "))).append("</p>\n");
        }
        body.append(switcher(entries, texts.rendering()));
        final Map<String, List<PageEntry>> sections = new LinkedHashMap<>();
        entries.forEach(entry -> sections.computeIfAbsent(entry.section(), key -> new ArrayList<>()).add(entry));
        final MarkdownDiagramPageAdapter.Anchors anchors = new MarkdownDiagramPageAdapter.Anchors();
        anchors.of(title);
        final StringBuilder contents = new StringBuilder("<ul>\n");
        final StringBuilder figures = new StringBuilder();
        for (final Map.Entry<String, List<PageEntry>> section : sections.entrySet()) {
            final String sectionAnchor = anchors.of(section.getKey());
            contents.append("<li><a href=\"#").append(sectionAnchor).append("\">").append(escapeHtml(section.getKey()))
                .append("</a>\n<ul>\n");
            figures.append("<h2 id=\"").append(sectionAnchor).append("\">").append(escapeHtml(section.getKey()))
                .append("</h2>\n");
            for (final PageEntry entry : section.getValue()) {
                final String anchor = anchors.of(entry.title());
                contents.append("<li><a href=\"#").append(anchor).append("\">").append(escapeHtml(entry.title()))
                    .append("</a></li>\n");
                figures.append("<h3 id=\"").append(anchor).append("\">").append(escapeHtml(entry.title()))
                    .append("</h3>\n").append(figure(entry, texts.missing(), texts.interactive()));
            }
            contents.append("</ul></li>\n");
        }
        contents.append("</ul>\n");
        return IMAGES.formatted(escapeHtml(title), body.toString() + contents + figures, texts.language());
    }

    /**
     * Renders the switch between the two text forms, if some diagram has an image of the other form.
     *
     * @param entries the diagrams
     * @param caption caption of the switch
     * @return the HTML text; empty without images of another form
     */
    static String switcher(final List<PageEntry> entries, final String caption) {
        return entries.stream().filter(entry -> entry.alternativeImage() != null).findFirst()
            .map(entry -> "<p class=\"switch\">" + escapeHtml(caption) + ": "
                + choice(entry.sourceLabel(), "default", true) + " "
                + choice(entry.alternativeLabel(), "alternative", false) + "</p>\n")
            .orElse("");
    }

    /**
     * Renders the image of one diagram, linked to the image file, with a link to the text it was rendered from.
     * With an image of the other text form, image and link carry both paths for the switch of the page.
     *
     * @param entry       the diagram
     * @param missing     sentence shown instead of an image that could not be rendered
     * @param interactive text of the link to the page drawing the diagram in the browser
     * @return the HTML text
     */
    static String figure(final PageEntry entry, final String missing, final String interactive) {
        final StringBuilder figure = new StringBuilder("<div class=\"figure\">\n");
        if (entry.image() == null) {
            figure.append("<p>").append(escapeHtml(missing)).append("</p>\n");
        } else {
            final String switching = entry.alternativeImage() == null ? ""
                : " data-default=\"" + escapeHtml(entry.image()) + "\" data-alternative=\""
                    + escapeHtml(entry.alternativeImage()) + "\"";
            figure.append("<a href=\"").append(escapeHtml(entry.image())).append('"').append(switching)
                .append("><img src=\"").append(escapeHtml(entry.image())).append("\" alt=\"")
                .append(escapeHtml(entry.title())).append('"').append(switching).append("></a>\n");
        }
        final List<String> links = new ArrayList<>();
        if (entry.source() != null) {
            links.add("<a href=\"" + escapeHtml(entry.source()) + "\">" + escapeHtml(entry.sourceLabel()) + "</a>");
        }
        if (entry.interactive() != null) {
            links.add("<a href=\"" + escapeHtml(entry.interactive()) + "\">" + escapeHtml(interactive) + "</a>");
        }
        if (!links.isEmpty()) {
            figure.append("<p>").append(String.join(" · ", links)).append("</p>\n");
        }
        return figure.append("</div>\n").toString();
    }

    /**
     * Returns the script that switches all images of a page between the two text forms.
     *
     * @return the script element
     */
    static String switchScript() {
        return SWITCH;
    }

    private static String choice(final String label, final String value, final boolean checked) {
        return "<label><input type=\"radio\" name=\"rendering\" value=\"" + value + "\"" + (checked ? " checked" : "")
            + "> " + escapeHtml(label) + "</label>";
    }

    /**
     * Escapes text for HTML content and attribute values.
     *
     * @param text the text
     * @return the escaped text
     */
    static String escapeHtml(final String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String escapeScript(final String text) {
        // inside <script type="text/plain"> only the end tag must not occur
        return text.replace("</script", "<\\/script").replace("</SCRIPT", "<\\/SCRIPT");
    }
}
