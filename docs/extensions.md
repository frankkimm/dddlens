# Extensions

dddlens reads projects and writes its outputs through extensions: the language Java, every technology of Java
(Spring Web, JAX-RS, JPA, Kafka, …), the role sources jMolecules and DomainLifeCycles, the JSON exports and the page
formats Markdown, AsciiDoc and HTML. The shipped extensions come with dddlens; further ones come as jars of their own
and need no change of dddlens.

The extension points are not yet promised to stay stable: their version is `0.x`, and an extension must be built for
exactly the version of the running dddlens. They become stable once a second language confirms them.

## Loading and switching off

| Way | Load | Switch off |
|---|---|---|
| Workspace file (`run`, web UI, full run) | `plugins.load` | `plugins.disable` |
| Command line | `--plugin <coordinate\|jar>` | `--disable-plugin <id>` |
| Maven plugin | `<dependencies>` of the plugin | `<disabledPlugins>` |

```yaml
# dddlens-workspace.yaml
plugins:
  load:
    - com.example:dddlens-acme-routes:1.2.0          # Maven coordinate, resolved with its dependencies
    - artifact: com.example:dddlens-export-graphml:0.3.0
      repository: https://repo.example.com/maven2    # optional further repository
    - plugins/my-extension.jar                       # jar, relative to the workspace file
  disable:
    - java-kafka                                     # identifier of a shipped or loaded extension
```

```text
dddlens run dddlens-workspace.yaml --plugin ./my-extension.jar --disable-plugin java-kafka
```

```xml
<plugin>
  <groupId>de.kimmlingen.dddlens</groupId>
  <artifactId>dddlens-maven-plugin</artifactId>
  <configuration>
    <disabledPlugins>
      <disabledPlugin>java-kafka</disabledPlugin>
    </disabledPlugins>
  </configuration>
  <dependencies>
    <dependency>
      <groupId>com.example</groupId>
      <artifactId>dddlens-acme-routes</artifactId>
      <version>1.2.0</version>
    </dependency>
  </dependencies>
</plugin>
```

The options of the command line add to the section of the workspace file. The `dddlens.yaml` of an application names
no extensions. Without any of this only the shipped extensions run, all switched on.

## What dddlens tells about them

- `dddlens --version` lists every extension with identifier, kind, version, origin and whether it is switched on.
- The model export lists them below `generator.extensions` (`id`, `kind`, `version`, `origin`, `source`, `enabled`).
- The report names the extensions of the user and the switched off ones in the section *Extensions*; reports of runs
  with the shipped extensions only stay as they were.
- A module that uses a library of a switched off technology gets the finding `DDDLENS-136`.

## Errors

| Case | Behaviour |
|---|---|
| Coordinate cannot be resolved, jar not found | the run ends naming the coordinate or path |
| Extension built for another version of the extension points | the run ends naming the extension and both versions |
| Two extensions with one identifier | the run ends naming both, with their origins |
| Unknown identifier to switch off | the run ends naming it and the known identifiers |
| An extension throws while it reads | the run ends naming the extension and the cause; nothing is left out silently |
| Two technologies describe one endpoint differently | finding `DDDLENS-135`; the technology first by identifier counts |

## Writing an extension

An extension is a class with a constructor without arguments, registered in `META-INF/services` under the interface
it implements. One jar may hold several extensions. Depend on `dddlens-java` (for a technology of Java) or
`dddlens-spi` with scope `provided`; dddlens brings them at run time.

| Kind | Interface | Registered under |
|---|---|---|
| Technology of Java | `de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology` | the same name |
| Export format | `de.kimmlingen.dddlens.spi.ExportExtension` | the same name |
| Role source | `de.kimmlingen.dddlens.spi.RoleSourceExtension` | the same name |
| Language | `de.kimmlingen.dddlens.spi.LanguageExtension` | the same name |
| Interface description (OpenAPI, AsyncAPI) | `de.kimmlingen.dddlens.spi.ApiDescriptionExtension` | the same name |

`describe()` returns identifier, kind, version, the version of the extension points (`SpiVersion.CURRENT`) and, for a
technology, the language (`java`).

### A technology of Java

A technology implements only the hooks it needs; all of them have defaults that recognise nothing. They work on the
Java API of dddlens (`JavaType`, `JavaMethod`, `JavaField`, `JavaAnnotation`, `JavaCode`), not on a bytecode
library. The building blocks `PathMappings`, `ClientCalls`, `Listeners` and `Senders` cover the patterns several
technologies share.

| Hooks | What they tell |
|---|---|
| `controller`, `endpoints`, `path`, `endpoint` | inbound HTTP: classes that serve requests and their endpoints |
| `clientOperations`, `declaredClient`, `restClient`, `programmaticClient` | clients of partner systems |
| `received`, `sent` | message channels |
| `entity`, `managedEntity`, `repository`, `databaseAccess`, `databaseCall` | persistence |
| `mapper`, `mapperUses`, `mappingTarget` | mappers |
| `configuredValue` | values from the configuration injected into a field or a constructor parameter, e.g. a base address or the name of a target; a field set from such a parameter carries the same value ([events.md](events.md#names-from-the-configuration)) |
| `valueFactories` | calls that make an object from their first argument, e.g. a queue from its name (`jakarta/jms/Session#createQueue`), so that the value stays known |
| `serializers` | calls that serialise their first argument, so that a channel sending the result knows its message type (`ObjectMapper#writeValueAsString`) |
| `hints` | names dddlens itself does not know: groups of libraries, framework packages, annotations of inbound interfaces, services and persistence types, packages of DDD markers |
| `recognisedTypes` | types whose absence in the sources hides an interface |

```java
public class AcmeRoutesTechnology implements JavaTechnology {

    @Override
    public Extension describe() {
        return new Extension("acme-routes", ExtensionKind.TECHNOLOGY, "1.0.0", SpiVersion.CURRENT, "java");
    }

    @Override
    public boolean controller(final JavaType type, final JavaCode code) {
        return !type.isInterface() && type.annotated("com.example.acme.AcmeService");
    }

    @Override
    public Optional<HttpEndpoint> endpoint(final JavaMethod method, final String typePath) {
        return method.annotation("com.example.acme.AcmeRoute").map(route -> new HttpEndpoint(
            route.text("method").orElse("POST"), typePath, route.text("value").orElse("")));
    }
}
```

The example extension `dddlens-examples/acme-plugin` shows a complete technology and a further export format; the
example application `dddlens-examples/order-acme` uses its annotations.

`JavaCode` hands a technology what dddlens knows beyond one type: `configuredValue` of a field, `creations` (the
calls of the factories the technologies name, with the comparison of a field with an enum constant their branch
depends on) and `serializes` for a call site.

### Version of the extension points

The extension points have the version 0.2 (`SpiVersion.CURRENT`). Before 1.0 an extension is loaded only by the
version it was built for; rebuild an extension for 0.1 against this version. 0.2 added the hooks `configuredValue` of
a parameter, `valueFactories` and `serializers` of a technology, `creations` and `serializes` of `JavaCode` and
`settings()` of a `LanguageExtension`, which reads the configuration files of an application; all have defaults, so
that the source of an extension for 0.1 stays valid.

### An export format

A further format implements at least `modelExport()`; every run then writes its file next to `model.json`. The other
exports may return `null`. Comparisons read the JSON exports only.
