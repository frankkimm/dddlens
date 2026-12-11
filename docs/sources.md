# Sources: analysing and documenting without a build

dddlens reads the facts of an application from compiled classes or from its Java sources. From sources a project
need not be built: dddlens compiles it itself into a temporary folder, without Maven, without tests and without
annotation processors, and reads the result exactly like the classes of a build. Nothing is written into the project.
Within one process the compiled sources of an application are kept and compiled again only when sources, resources,
POMs, class path or compiler settings changed, e.g. between the runs and the rules of the web UI ([ui.md](ui.md)).

## Choosing the basis

| `source` | With a project directory or repository | Without |
|---|---|---|
| `auto` (default) | the build command runs if there is one; then the classes in `target/classes` of the modules if every analysed module has them, otherwise the sources | artifacts from the repository, as before |
| `classes` | `target/classes` of the modules; missing classes are an error | as before |
| `sources` | the sources; no build command runs | error: a project is needed |

Modules of the project never come from the local Maven repository, so an installed older state is never read by
accident. Dependencies outside the project are resolved with the Maven settings of the user.

Set it per application in the workspace file (`source`), for all applications with `--source` on the command line or
`dddlens.source` for the goals.

## Workspace file

```yaml
version: 1
checkouts: .dddlens/repositories          # folder for fetched repositories (default)
applications:
  - name: shop
    directory: ../shop                    # project directory with the root pom.xml or a Gradle build
    # analysis: left out = every module with sources
  - name: petclinic
    repository:                           # dddlens fetches the repository at this state
      url: https://github.com/spring-projects/spring-petclinic
      commit: 500158f732419217507c7656904b8e6aa1bcc0d6   # full hash, or tag: v1.2
  - name: jpa-example
    repository: { url: "https://github.com/xmolecules/jmolecules-examples", tag: v1.0.0 }
    directory: jmolecules-example-spring-data-jpa       # with a repository: a folder inside the copy
    source: sources
```

With `directory` or `repository` the list `analysis` is optional; without it every module with sources is analysed,
aggregator modules (`pom`) are left out. Named artifacts are looked up among the modules of the project.

See [workspace.md](workspace.md) for all keys.

## Gradle projects

A folder without `pom.xml` that holds a Gradle build (`settings.gradle[.kts]` or `build.gradle[.kts]`) is read from
the text of its scripts, Groovy or Kotlin; Gradle never runs. Its modules are the projects of the settings
(`include`, renamed projects, `projectDir`), each with group and version as artifact
(`group`, `version`, also from `allprojects`/`subprojects` of the root script and from `gradle.properties`), the
language level of `toolchain`, `sourceCompatibility` or `options.release`, the sources in `src/main/java`, the
resources in `src/main/resources` and the classes of a build in `build/classes/java/main`. Dependencies of
`implementation`, `api`, `compileOnly` and `compileOnlyApi` are read as `"group:artifact:version"`, as map
(`group: …, name: …, version: …`), from the version catalog `gradle/libs.versions.toml` (`libs.…`, also bundles) or
as another project; versions left out come from `platform(…)`, `enforcedPlatform(…)`, `constraints`, `mavenBom` and
from the BOM of the Spring Boot plugin (`SpringBootPlugin.BOM_COORDINATES`, or the plugin
`io.spring.dependency-management`). Repositories declared with `maven { url … }` are asked as well.

A folder inside a Gradle build uses the settings, `gradle.properties` and catalog of that build; its modules are the
projects in the folder. A project of the build outside the folder is no module: with a version that can be read it is
taken from a repository, otherwise it is named under _Unresolved dependencies_; its own dependencies are resolved
either way. To compile such projects from their sources, give the folder of the build as `directory` and name the
analysed projects under `analysis`: the other projects are compiled along with them.

Build logic in `buildSrc`, convention plugins and other plugins is not read, nor are Kotlin sources; whatever the
scripts do not show as text is named as not resolved.

## Fetched repositories

dddlens fetches only the requested commit or tag with the installed git, without submodules, into a folder per
address below `checkouts` (`<host>/<path>`). A copy at the requested state is used again without network access;
`--no-fetch` forbids fetching. A copy with local changes or of another address is never changed: the application
fails and the copy stays as it is. Branches are no fixed state and are rejected. Credentials are those of the
installed git.

## What the sources cannot show

Report and export name the basis (section *Basis* in `report.md` and `analysis/analysis-report.md`, object `basis` in
`model.json` and `analysis.json`) and what the sources did not show:

- **Types not available**: types referred to but found neither in the project nor in a dependency, usually generated
  during the build (OpenAPI interfaces, MapStruct implementations). No role rests on them. A mapper method whose
  signature names such a type contributes no mapping; a use case that calls a mapper without its generated
  implementation ends there (finding `DDDLENS-117`). A controller that implements a missing interface named `…Api`
  (Spring `@RestController`, JAX-RS with its own `@Path`) gets one endpoint per public method of its own with the
  path of the class and the HTTP method `GENERATED`; a frontend whose descriptions name an operation with the method
  name as `operationId` completes it with HTTP method and path ([frontends.md](frontends.md#matching)), as the OpenAPI
  generator names the methods after the operations. The completed endpoints hold in the frontend views and in the
  system overview, where clients of other applications are matched with them as well. Without such a description
  the endpoint stays `GENERATED`.
- **Methods that could not be compiled**: the compiler replaces the body of such a method; it contributes no calls
  to sequences and adapter models. A type with a missing supertype or field type loses all its method bodies, for
  example a controller that implements a generated API interface.
- **Lombok**: if Lombok is on the class path of the project, it takes part through its agent (or delombok), so
  getters, builders and constructors exist. Otherwise calls of generated members make their methods uncompilable.
  The compiler process with the agent reads its arguments from a file, so that a class path longer than a command
  line under Windows does not switch Lombok off.
- **Skipped files**: Kotlin, Groovy and Scala files, and Java files with syntax errors.
- **Unresolved dependencies**: dependencies that could not be resolved; their types count as not available.

For the same code, sources and classes give the same roles, relations, diagrams and exports; only the basis
differs. For a method reference to a private method of a nested class the Eclipse compiler refers to a synthetic
method (`access$0`), where javac refers to the method itself; dddlens follows such a call to the member, so the
chains of use cases are the same. The source lines of the calls of a use case (`steps` in the export, the code at a
call in the web UI) may differ by one for a call over several lines, or be missing: javac names the line of the
method name, the Eclipse compiler the line where the expression starts.

## Goals

The goals `diagram` and `analyze` take the parameter `source` (`dddlens.source`, default `auto`): without compiled
classes in the output directory they compile the sources of the project. In a multi-module project that was never
built, Maven may fail to resolve the sibling modules before dddlens runs; use the command line with a workspace file
for such projects.

## Public examples

The [showcase](https://github.com/frankkimm/dddlens-showcase), a repository of its own, documents public DDD and
hexagonal repositories this way, each at a fixed commit, and keeps the results in its gallery. Its
`public-examples/dddlens-workspace.yaml` names them; `mvn verify` there fetches and checks them with the dddlens
version installed from this repository.
