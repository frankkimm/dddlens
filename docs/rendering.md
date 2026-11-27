# Rendering: diagram model, images and the diagram page

dddlens builds every diagram from its own diagram model and writes it as nomnoml and PlantUML text, as an HTML page
and, if you ask for it, as SVG images and a Markdown page that shows all images. No script and no installation of
Graphviz, Node.js or PlantUML is needed.

## One model, two text forms

Domain, adapter and system diagrams are first a picture: boxes, frames around the roots of the model, edges and a
legend. The writers turn the same picture into nomnoml and into PlantUML, so both forms show the same types and the
same relations. Sequence diagrams exist in PlantUML only.

The domain diagrams no longer come from the DomainLifeCycles diagrammer. DomainLifeCycles is still used to read the
call order of command processing for the sequence diagrams (that is why dddlens still writes woven copies of classes
to `enhanced-classes/` when sequences are switched on).

## Images

Add `svg` to the formats:

```yaml
output:
  formats: [nomnoml, plantuml, html, svg]
  svg:
    sources: [plantuml, nomnoml]   # which text forms become images; default [plantuml]
```

| File | Rendered from |
|---|---|
| `domain/aggregate-Order.plantuml.svg` | PlantUML |
| `domain/aggregate-Order.svg` | nomnoml |
| `sequences/sequence-PlaceOrder.plantuml.svg` | PlantUML (sequences have no nomnoml form) |

An image is rendered from the model even if its text form is not among the formats. A diagram that cannot be
rendered becomes the finding `DDDLENS-114` (error) and keeps no image of an earlier run; all other files are written.
Removing `svg` or a source removes the images of the next run.

### Renderers loaded on demand

The renderers are separate artifacts, `de.kimmlingen.dddlens:dddlens-renderer-plantuml` and
`dddlens-renderer-nomnoml` in the version of dddlens. dddlens resolves them through Maven only when images are asked
for, with the Maven settings of the running Maven session (Maven goal) or of the user (`~/.m2/settings.xml`,
command line), that is from Maven Central or your mirror.
Neither the plugin nor the command line carries them: a run without `svg` downloads nothing.

| Renderer | Contains |
|---|---|
| `plantuml` | PlantUML (`net.sourceforge.plantuml:plantuml-mit`), Graphviz as WebAssembly (`org.mvnpm.at.viz-js:viz`) run by GraalJS and GraalWasm, the font Liberation Sans |
| `nomnoml` | nomnoml 1.7.0 and graphre 0.1.3 (both MIT) run by GraalJS |

Offline, the renderers must already be in the local repository; run once with network access, or deploy them to
your repository manager. A renderer that cannot be resolved is reported once as `DDDLENS-114` with its coordinates
and the cause.

```yaml
output:
  svg:
    isolation: process      # process: a JVM of its own (default); in-process: a class loader of its own
    timeout: 60s            # per diagram
    versions:               # optional; replace the libraries the renderers come with
      plantuml: 1.2025.10
      graphviz: 3.31.0
```

With `isolation: process` the renderers run in a JVM of their own, started with the Java of the build; dddlens and
your build stay free of GraalJS. The JVM of a renderer is started with its first images and kept for all further images
of the run, also those of the other applications of a workspace; it ends with dddlens, and a new one starts after a
renderer failed or exceeded its time limit. `in-process` loads the renderers with a class loader of their own.

### Layouts

| `svg.layout` | Layout of PlantUML diagrams |
|---|---|
| `graphviz` (default) | Graphviz 16 as WebAssembly, no installation, the same on every operating system; a large diagram (PlantUML text of 12,000 characters or more) is laid out by an installed Graphviz if there is one, since WebAssembly runs without JIT in a plain JVM and takes minutes there |
| `smetana` | the Java port of Graphviz inside PlantUML; fails on large diagrams |
| `graphviz-local` | the installed program `dot` for every diagram; the images depend on the installed version |

The installed `dot` is the one set for this computer (web UI, *Settings*, kept in `~/.dddlens/settings.yaml` for all
workspaces), else the one on the path, else the one at the places installers put it (`C:\Program Files\Graphviz\bin`,
`/opt/homebrew/bin`, `/usr/local/bin`, `/usr/bin`). Without one, large diagrams stay with WebAssembly. Images laid out
by an installed Graphviz may differ slightly from those of WebAssembly.

Class diagrams ask Graphviz for its newer ranking (`newrank`): with the older one, large diagrams with many frames
fail in Graphviz (`trouble in init_rank`) and show frames lying on top of each other.

nomnoml lays out its diagrams itself.

### The same images everywhere

Two runs give byte-identical images, on Windows as on Linux: Graphviz runs as WebAssembly, PlantUML measures its
texts with the font that comes with the renderer, and nomnoml measures texts with a fixed table. The images carry
neither their source nor the version of the renderer. You can therefore commit them and review their diff.

`background: white` (default) or `transparent` sets the background of both forms.

## The diagram page

With `svg`, dddlens writes `diagrams.md` (`legacy-de`: `diagramme.md`) next to `index.html`: title and versions, a
table of contents and one image per diagram in the sections of the overview page, each with a link to the text it
was rendered from. It renders on GitHub and in IDEs and replaces scripts that render images for a README.

```yaml
output:
  page:
    enabled: true       # default with svg
    source: plantuml    # plantuml|nomnoml; must be among svg.sources; sequences always PlantUML
    name: diagrams.md
```

An image that could not be rendered appears as a sentence that points to the report. The entry page of a workspace
links the page when it exists.

## The overview in the browser

With `svg` and `html`, `index.html` shows the same images as the diagram page, for the browser: title and versions,
a link to the report (`report.html`, the assignment report as HTML), a table of contents and one image per diagram.
The image of the text form of the page comes first; a switch shows the images of the other form instead, when both
forms are rendered. Below every image are links to its text and to the page that draws the diagram with nomnoml in
the browser. Sequence diagrams always show their PlantUML image. Without `svg`, `index.html` lists the diagrams and
links the pages that draw them, sequence diagrams their text.

The report of the system overview shows the images of its two diagrams in the same way.

## System overview

The keys are the same, directly under `system` in the workspace file (because `system.output` already is the output
directory):

```yaml
system:
  formats: [nomnoml, plantuml, html, svg]
  svg: { sources: [plantuml] }
  page: { source: plantuml }
```

The system page shows the component diagram and the context map; images that cannot be rendered become findings of
the system overview.
