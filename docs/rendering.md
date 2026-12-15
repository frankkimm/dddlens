# Rendering: diagram model, images and the diagram page

dddlens builds every diagram from its own diagram model and writes it as nomnoml and PlantUML text, as an HTML page
and, by default, as SVG images and a Markdown page that shows all images. No script and no installation of
Graphviz, Node.js or PlantUML is needed.

## One model, two text forms

Domain, adapter and system diagrams are first a picture: boxes, frames around the roots of the model, edges and a
legend. The writers turn the same picture into nomnoml and into PlantUML, so both forms show the same types and the
same relations. Sequence diagrams exist in PlantUML only.

The domain diagrams no longer come from the DomainLifeCycles diagrammer. DomainLifeCycles is still used to read the
call order of command processing for the sequence diagrams (that is why dddlens still writes woven copies of classes
to `enhanced-classes/` when sequences are switched on).

## Images

Images are on by default: without `formats` the output is `[nomnoml, plantuml, html, svg]`, and both text forms
become images.

```yaml
output:
  formats: [nomnoml, plantuml, html, svg]   # the default
  svg:
    sources: [plantuml, nomnoml]   # which text forms become images; the default
```

**Without images:** name the formats without `svg`, e.g. `formats: [nomnoml, plantuml, html]`. dddlens then
renders nothing and needs no renderer; a run is faster, which matters for large workspaces and in tests. Only
PlantUML images: `svg: { sources: [plantuml] }`.

| File | Rendered from |
|---|---|
| `domain/aggregate-Order.plantuml.svg` | PlantUML |
| `domain/aggregate-Order.svg` | nomnoml |
| `sequences/sequence-PlaceOrder.plantuml.svg` | PlantUML (sequences have no nomnoml form) |

An image is rendered from the model even if its text form is not among the formats. A diagram that cannot be
rendered becomes the finding `DDDLENS-114` (error) and keeps no image of an earlier run; all other files are written.
Removing `svg` or a source removes the images of the next run.

### Renderers loaded on demand

The renderers are separate artifacts, `de.kimmlingen.dddlens:dddlens-renderer-plantuml`,
`dddlens-renderer-nomnoml` and `dddlens-renderer-bpmn` in the version of dddlens. dddlens resolves them through Maven
only when images are written, which is the default, with the Maven settings of the running Maven session (Maven goal) or of the user (`~/.m2/settings.xml`,
command line), that is from Maven Central or your mirror.
Neither the plugin nor the command line carries them: a run without `svg` downloads nothing.

| Renderer | Contains |
|---|---|
| `plantuml` | PlantUML (`net.sourceforge.plantuml:plantuml-mit`), Graphviz as WebAssembly (`org.mvnpm.at.viz-js:viz`) run by GraalJS and GraalWasm, the font Liberation Sans |
| `nomnoml` | nomnoml 1.7.0 and graphre 0.1.3 (both MIT) run by GraalJS |
| `bpmn` | bpmn-js 18.33.1 (bpmn.io licence: the bpmn.io logo stays visible in every image), svgdom, the font Arimo 1.33 (SIL Open Font License 1.1) run by GraalJS |

Offline, the renderers must already be in the local repository (the one set under *This computer* in the web UI, or
`-Dmaven.repo.local`); run once with network access, or deploy them to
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

### Processes

BPMN models with a drawing of their own (`bpmndi`) become images as they are drawn, one per process and version:
`processes/<key>.bpmn.svg` for the leading version, `processes/<key>@<n>.bpmn.svg` for the further ones. They
need no `svg.sources` entry; the format `svg` is enough. Each element of the leading version links to its row on
the architecture page (`architecture.html#process-<key>-<element>`), and the architecture page shows the image in
the section of the process. Models without a drawing get no image; their elements are listed all the same.

The renderer `bpmn` is provided only for missing images. Rendered images are kept in `cache/bpmn` of the central folder
(`~/.dddlens` or `DDDLENS_HOME`, [ui.md](ui.md#central-folder-dddlens_home)), by
the SHA-256 of the model and the version of the renderer; the folder stays below 200 MB, the images used longest ago
go first. The links are put in after the cache, so a renamed page needs no new image.

```yaml
output:
  svg:
    cache: false            # render the images of processes every time
```

On the command line `dddlens run --no-cache` does the same for one run. Images in the web app are drawn by bpmn-js
in the browser, in the colours of the light or dark appearance; the static images stay light.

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
links the pages that draw them, sequence diagrams their text. In a workspace, once a run of all applications has
written the system overview, `index.html` and the architecture page of each application also link that overview.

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

### Systems of the boxes

When applications, frontends or external systems name the system they belong to (`system` in the workspace file or
`spec.system` in the software catalogue, see [workspace.md](workspace.md#systems-of-the-boxes)), the context map and
the component diagram draw the **outline** of each box in the color of its system; the fill and the stereotypes keep
showing kind and classification. A planned external system keeps its dashed line, in the color of its system.

- nomnoml gets one style per kind and system that is used (`stroke=<color>`); nomnoml draws every line 3 px wide.
  PlantUML gets the color per element (`#<fill>;line:<color>`) and the hidden stereotype `<<outlined>>` (planned:
  `<<outlineddashed>>`), whose style draws the outline 3 px wide (planned: dashed). The web UI draws the outline 3 px
  wide as well.
- Both diagrams get a legend that names each system by its title in its color (PlantUML: bold colored text on white), _without system_ only if a box has
  none next to boxes with one, and the sentence that each box is a bounded context of its own.
- The colors come from a palette of eight dark colors of clearly different hues: blue `#0A47B5`, orange `#853D00`,
  green `#0F5E12`, purple `#6F27A8` and red `#A3111B` first, as they differ most, then teal `#00595C`, magenta
  `#93166F` and olive `#525500`, given to the systems in the order of their names. nomnoml writes the text of a box
  in the color of its outline, so each color keeps a contrast of at least 4.5:1 (WCAG AA) against every fill of the
  boxes, the strong green of the core domain included. The web UI and the page of the overview use the same colors;
  on a dark surface the web UI lightens them (55 % of the color, 45 % white).
  Without any system the diagrams look as before.

## Icons of the resources

The trees of resources ([operations.md](operations.md)) draw each resource with the icon of its kind. The icons of
Kubernetes come from [kubernetes/community](https://github.com/kubernetes/community/tree/main/icons) (Apache License
2.0); kinds without one (Argo CD, Helm, Istio, OpenShift, ServiceMonitor, ExternalSecret and others) get an icon drawn
by dddlens in the same style: the blue heptagon with a white border, a white symbol of
[Tabler Icons](https://github.com/tabler/tabler-icons) (MIT License) and a short label below. The sources and licences
are listed in `dddlens-deployment/src/main/icons/NOTICE.md`.

The build of `dddlens-deployment` writes every icon with its label for the cards, a small one without label for the
lines of text and a PlantUML sprite. PlantUML diagrams draw the sprites; nomnoml cannot show images and names the
kind instead.
Findings at a resource are drawn in red, so that they are visible without a legend.
