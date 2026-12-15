package de.kimmlingen.dddlens.adapter.out.java.sources;

import de.kimmlingen.dddlens.application.rolemodel.model.LombokUse;
import de.kimmlingen.dddlens.application.rolemodel.model.SkippedFile;
import de.kimmlingen.dddlens.application.workspace.model.CompiledSources;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Compiling sources with the Eclipse compiler")
class EcjSourceCompilationAdapterTest {

    @TempDir
    private Path project;

    @TempDir
    private Path target;

    private final EcjSourceCompilationAdapter adapter = new EcjSourceCompilationAdapter();

    @Test
    @DisplayName("zählt die kompilierten Quelldateien, wenn jemand dem Fortschritt folgt")
    void shouldCountTheCompiledFiles() throws IOException {
        final ProjectModule domain = module("shop-domain", "25");
        write(domain, "demo/domain/Order.java", "package demo.domain; public record Order(OrderId id) {}");
        write(domain, "demo/domain/OrderId.java", "package demo.domain; public record OrderId(String value) {}");
        final List<int[]> counts = new java.util.concurrent.CopyOnWriteArrayList<>();

        WorkProgress.with((done, total, item) -> counts.add(new int[] {done, total}),
            () -> adapter.compile(List.of(domain), List.of(), List.of(), target));

        assertThat(counts).isNotEmpty();
        assertThat(counts.getLast()[0]).isEqualTo(counts.getLast()[1]).isPositive();
        assertThat(EcjCompiler.Progress.file("Compiling C:\\work\\demo\\Order.java")).isEqualTo("Order.java");
        assertThat(EcjCompiler.Progress.file(null)).isNull();
    }

    @Test
    @DisplayName("writes one class directory per module in the form artifactId/target/classes, with its resources")
    void shouldWriteClassDirectoryPerModule() throws IOException {
        final ProjectModule domain = module("shop-domain", "25");
        write(domain, "demo/domain/Order.java", """
            package demo.domain;
            public record Order(OrderId id, Status status) {
                public enum Status { NEW, DONE }
                public String label() {
                    return switch (status) { case NEW -> "new"; case DONE -> "done"; };
                }
                public Runnable task() { return () -> System.out.println(id); }
            }
            """);
        write(domain, "demo/domain/OrderId.java", "package demo.domain; public record OrderId(String value) {}");
        resource(domain, "db/changelog.xml", "<databaseChangeLog/>");

        final CompiledSources compiled = adapter.compile(List.of(domain), List.of(), List.of(), target);

        final Path classes = target.resolve("shop-domain/target/classes");
        assertThat(compiled.classDirectories()).containsExactly(classes);
        assertThat(classes.resolve("demo/domain/Order.class")).exists();
        assertThat(classes.resolve("demo/domain/Order$Status.class")).exists();
        assertThat(classes.resolve("db/changelog.xml")).hasContent("<databaseChangeLog/>");
        assertThat(compiled.report().filesRead()).isEqualTo(2);
        assertThat(compiled.report().missingTypes()).isEmpty();
        assertThat(compiled.report().uncompilableMethods()).isEmpty();
        assertThat(compiled.report().lombok()).isEqualTo(LombokUse.NONE);
    }

    @Test
    @DisplayName("gives the same annotations, members and record parts as javac, without annotations of the sources")
    void shouldMatchJavacOnAnnotationsAndGeneratedParts() throws IOException {
        final ProjectModule module = module("shop", "25");
        write(module, "demo/Marker.java", """
            package demo;
            import java.lang.annotation.*;
            @Retention(RetentionPolicy.SOURCE) public @interface Marker {}
            """);
        write(module, "demo/Kept.java", """
            package demo;
            import java.lang.annotation.*;
            @Retention(RetentionPolicy.RUNTIME) public @interface Kept { String value(); }
            """);
        write(module, "demo/Order.java", """
            package demo;
            @Marker @Kept("order") @SuppressWarnings("unused")
            public record Order(String id, int count) {
                public enum State { NEW, DONE }
                public Order { if (count < 0) { throw new IllegalArgumentException(); } }
            }
            """);

        adapter.compile(List.of(module), List.of(), List.of(), target);
        final Path javac = project.resolve("javac");
        final javax.tools.JavaCompiler compiler = javax.tools.ToolProvider.getSystemJavaCompiler();
        try (var files = compiler.getStandardFileManager(null, null, java.nio.charset.StandardCharsets.UTF_8);
                var sources = Files.walk(module.sourceRoots().getFirst())) {
            compiler.getTask(null, files, null, List.of("-d", javac.toString(), "-parameters", "-proc:none"), null,
                files.getJavaFileObjectsFromPaths(sources.filter(path -> path.toString().endsWith(".java")).toList()))
                .call();
        }

        for (final String type : List.of("demo/Order.class", "demo/Order$State.class")) {
            assertThat(shape(target.resolve("shop/target/classes").resolve(type)))
                .as(type).isEqualTo(shape(javac.resolve(type)));
        }
        assertThat(shape(target.resolve("shop/target/classes/demo/Order.class")))
            .contains("@Ldemo/Kept;").doesNotContain("Marker", "SuppressWarnings");
    }

    /** Annotations, fields and methods of a class without synthetic members, as the readers of dddlens see it. */
    private static java.util.SortedSet<String> shape(final Path classFile) throws IOException {
        final java.lang.classfile.ClassModel model = java.lang.classfile.ClassFile.of().parse(Files.readAllBytes(
            classFile));
        final java.util.SortedSet<String> shape = new java.util.TreeSet<>();
        model.findAttribute(java.lang.classfile.Attributes.runtimeVisibleAnnotations()).ifPresent(annotations ->
            annotations.annotations().forEach(annotation -> shape.add("@" + annotation.className().stringValue())));
        model.fields().stream().filter(field -> (field.flags().flagsMask() & 0x1000) == 0)
            .forEach(field -> shape.add("field " + field.fieldName() + " " + field.fieldType()));
        model.methods().stream().filter(method -> (method.flags().flagsMask() & 0x1040) == 0)
            .forEach(method -> shape.add("method " + method.methodName() + method.methodType()));
        return shape;
    }

    @Test
    @DisplayName("names missing types with the types that refer to them, missing supertypes and the methods that could not be compiled")
    void shouldReportMissingTypes() throws IOException {
        final ProjectModule web = module("shop-web", null);
        write(web, "demo/web/OrderController.java", """
            package demo.web;
            import demo.api.OrdersApi;
            public class OrderController implements OrdersApi {
                public int handle() { return 1; }
            }
            """);
        write(web, "demo/web/Mapper.java", """
            package demo.web;
            public class Mapper {
                private Generated generated;
                public int size() { return generated.size(); }
                public int fine() { return 2; }
            }
            """);

        final CompiledSources compiled = adapter.compile(List.of(web), List.of(), List.of(), target);

        final Path classes = target.resolve("shop-web/target/classes");
        assertThat(classes.resolve("demo/web/OrderController.class")).exists();
        assertThat(compiled.report().missingTypes()).containsKeys("Generated", "OrdersApi");
        assertThat(compiled.report().missingTypes().get("Generated")).containsExactly("demo.web.Mapper");
        assertThat(compiled.report().missingTypes().get("OrdersApi")).containsExactly("demo.web.OrderController");
        // the compiler leaves the missing interface out of the class file; the source names it
        assertThat(compiled.report().missingSupertypes()).containsOnlyKeys("demo.web.OrderController");
        assertThat(compiled.report().missingSupertypes().get("demo.web.OrderController")).containsExactly("OrdersApi");
        // A type with an unresolved field or supertype loses all method bodies, not only the affected ones.
        assertThat(compiled.report().uncompilableMethods()).contains("demo.web.Mapper#size", "demo.web.Mapper#fine",
            "demo.web.OrderController#handle");
    }

    @Test
    @DisplayName("skips files in other languages and files with syntax errors")
    void shouldSkipOtherLanguagesAndSyntaxErrors() throws IOException {
        final ProjectModule module = module("shop", "17");
        write(module, "demo/Good.java", "package demo; public class Good {}");
        write(module, "demo/Broken.java", "package demo; public class Broken { void x( }");
        write(module, "demo/Script.kt", "package demo\nclass Script");

        final CompiledSources compiled = adapter.compile(List.of(module), List.of(), List.of(), target);

        assertThat(compiled.report().skippedFiles()).extracting(SkippedFile::path, SkippedFile::reason)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("shop/src/main/java/demo/Broken.java",
                    SkippedFile.Reason.SYNTAX_ERROR),
                org.assertj.core.groups.Tuple.tuple("shop/src/main/java/demo/Script.kt",
                    SkippedFile.Reason.OTHER_LANGUAGE));
        assertThat(compiled.report().filesRead()).isEqualTo(1);
        assertThat(target.resolve("shop/target/classes/demo/Good.class")).exists();
        assertThat(target.resolve("shop/target/classes/demo/Broken.class")).doesNotExist();
    }

    @Test
    @DisplayName("resolves types of a supporting module from its sources without writing its classes")
    void shouldResolveSupportingModuleFromSources() throws IOException {
        final ProjectModule domain = module("shop-domain", null);
        final ProjectModule application = module("shop-application", null);
        write(domain, "demo/domain/Order.java", "package demo.domain; public class Order { public int n() { return 1; } }");
        write(application, "demo/app/PlaceOrder.java", """
            package demo.app;
            import demo.domain.Order;
            public class PlaceOrder { public int run(Order order) { return order.n(); } }
            """);

        final CompiledSources compiled = adapter.compile(List.of(application), List.of(domain), List.of(), target);

        assertThat(target.resolve("shop-application/target/classes/demo/app/PlaceOrder.class")).exists();
        assertThat(target.resolve("shop-application/target/classes/demo/domain")).doesNotExist();
        assertThat(target.resolve("shop-domain")).doesNotExist();
        assertThat(compiled.report().missingTypes()).isEmpty();
        assertThat(compiled.report().uncompilableMethods()).isEmpty();
    }

    @Test
    @DisplayName("uses the classes of a supporting module that was built")
    void shouldUseClassesOfBuiltSupportingModule() throws IOException {
        final ProjectModule domain = module("shop-domain", null);
        final ProjectModule application = module("shop-application", null);
        write(domain, "demo/domain/Order.java", "package demo.domain; public class Order {}");
        adapter.compile(List.of(domain), List.of(), List.of(), project.resolve("built"));
        Files.createDirectories(domain.outputDirectory().getParent());
        Files.move(project.resolve("built/shop-domain/target/classes"), domain.outputDirectory());
        Files.delete(domain.sourceRoots().getFirst().resolve("demo/domain/Order.java"));
        write(application, "demo/app/Use.java", "package demo.app; public class Use { demo.domain.Order order; }");

        final CompiledSources compiled = adapter.compile(List.of(application), List.of(domain), List.of(), target);

        assertThat(compiled.report().missingTypes()).isEmpty();
    }

    @Test
    @DisplayName("lets Lombok generate getters and builders when it is on the class path of the project")
    void shouldUseLombokAgent() throws IOException, URISyntaxException {
        final ProjectModule module = module("shop", "21");
        write(module, "demo/Customer.java", """
            package demo;
            @lombok.Getter
            @lombok.Builder
            public class Customer {
                private final String name;
                public int length() { return getName().length(); }
            }
            """);

        final CompiledSources compiled = adapter.compile(List.of(module), List.of(),
            List.of(lombok()), target);

        assertThat(compiled.report().lombok().mode()).isEqualTo(LombokUse.Mode.AGENT);
        assertThat(compiled.report().lombok().version()).isNotBlank();
        assertThat(compiled.report().uncompilableMethods()).isEmpty();
        assertThat(target.resolve("shop/target/classes/demo/Customer$CustomerBuilder.class")).exists();
    }

    @Test
    @DisplayName("keeps the Lombok agent with a class path longer than a command line under Windows")
    void shouldUseLombokAgentWithLongClassPath() throws IOException, URISyntaxException {
        final ProjectModule module = module("shop", "21");
        write(module, "demo/Customer.java", """
            package demo;
            @lombok.Getter
            @lombok.RequiredArgsConstructor
            public class Customer {
                private final String name;
                public int length() { return getName().length(); }
            }
            """);
        final List<Path> classpath = new ArrayList<>(List.of(lombok()));
        for (int index = 0; index < 400; index++) {
            classpath.add(target.resolve("repository/org/example/library-with-a-long-name-" + index + "/1.0.0/library-"
                + index + "-1.0.0.jar"));
        }

        final CompiledSources compiled = adapter.compile(List.of(module), List.of(), classpath, target);

        assertThat(String.join(";", classpath.stream().map(Path::toString).toList())).hasSizeGreaterThan(32_767);
        assertThat(compiled.report().lombok().mode()).isEqualTo(LombokUse.Mode.AGENT);
        assertThat(compiled.report().uncompilableMethods()).isEmpty();
    }

    @Test
    @DisplayName("writes one quoted argument per line with slashes in paths for the compiler process")
    void shouldWriteArgumentFile() {
        assertThat(EcjCompiler.argumentFile(List.of("-cp", "C:\\a b\\x.jar;C:\\y.jar", "src")))
            .isEqualTo("\"-cp\"\n\"C:/a b/x.jar;C:/y.jar\"\n\"src\"\n");
    }

    @Test
    @DisplayName("falls back to delombok when the agent does not work")
    void shouldFallBackToDelombok() throws IOException, URISyntaxException {
        final ProjectModule module = lombokModule();
        final EcjSourceCompilationAdapter withoutAgent = new EcjSourceCompilationAdapter(
            new EcjCompiler(java.time.Duration.ofMinutes(2)) {
                @Override
                boolean compileWithAgent(final Job job, final Path archive) {
                    return false;
                }
            });

        final CompiledSources compiled = withoutAgent.compile(List.of(module), List.of(), List.of(lombok()), target);

        assertThat(compiled.report().lombok().mode()).isEqualTo(LombokUse.Mode.DELOMBOK);
        assertThat(compiled.report().uncompilableMethods()).isEmpty();
        assertThat(target.resolve("shop/target/classes/demo/Customer.class")).exists();
    }

    @Test
    @DisplayName("compiles without Lombok and names it unavailable when neither the agent nor delombok works")
    void shouldMarkLombokUnavailable() throws IOException, URISyntaxException {
        final ProjectModule module = lombokModule();
        final EcjSourceCompilationAdapter withoutLombok = new EcjSourceCompilationAdapter(
            new EcjCompiler(java.time.Duration.ofMinutes(2)) {
                @Override
                boolean compileWithAgent(final Job job, final Path archive) {
                    return false;
                }

                @Override
                boolean delombok(final Path archive, final Path source, final Path copy, final List<Path> classpath,
                        final String encoding) {
                    return false;
                }
            });

        final CompiledSources compiled = withoutLombok.compile(List.of(module), List.of(), List.of(lombok()),
            target);

        assertThat(compiled.report().lombok().mode()).isEqualTo(LombokUse.Mode.UNAVAILABLE);
        assertThat(compiled.report().uncompilableMethods()).contains("demo.Customer#length");
    }

    @Test
    @DisplayName("fails with its own code when the compiler writes no log")
    void shouldFailWithoutLog() throws IOException {
        final ProjectModule module = module("shop", null);
        write(module, "demo/A.java", "package demo; public class A {}");
        final EcjSourceCompilationAdapter broken = new EcjSourceCompilationAdapter(
            new EcjCompiler(java.time.Duration.ofMinutes(2)) {
                @Override
                boolean compile(final Job job) {
                    return false;
                }
            });

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> broken.compile(List.of(module), List.of(),
            List.of(), target)).isInstanceOf(de.kimmlingen.dddlens.application.error.DddlensException.class)
            .hasMessageContaining("DDDLENS-013");
    }

    private ProjectModule lombokModule() throws IOException {
        final ProjectModule module = module("shop", "21");
        write(module, "demo/Customer.java", """
            package demo;
            @lombok.Getter
            public class Customer {
                private final String name = "x";
                public int length() { return getName().length(); }
            }
            """);
        return module;
    }

    @Test
    @DisplayName("compiles methods whose only problem is an annotation of a missing type, and still names the type")
    void shouldCompileMethodsBehindMissingAnnotations() throws IOException {
        final ProjectModule module = module("shop", null);
        write(module, "demo/Sender.java", """
            package demo;
            import com.example.docs.Publisher;
            public class Sender {
                private final StringBuilder out = new StringBuilder();
                @Publisher(channel = "orders")
                public void send(final String text) { out.append(text); }
            }
            """);

        final CompiledSources compiled = adapter.compile(List.of(module), List.of(), List.of(), target);

        assertThat(compiled.report().uncompilableMethods()).isEmpty();
        assertThat(compiled.report().missingTypes()).containsKey("Publisher");
        assertThat(compiled.report().missingTypes().get("Publisher")).containsExactly("demo.Sender");
        assertThat(Files.readString(target.resolve("shop/target/classes/demo/Sender.class"),
            StandardCharsets.ISO_8859_1)).contains("append").doesNotContain("Unresolved compilation");
        assertThat(compiled.report().filesRead()).isEqualTo(1);
    }

    @Test
    @DisplayName("without Lombok on the class path, methods calling generated members cannot be compiled")
    void shouldReportLombokCallsWithoutLombok() throws IOException {
        final ProjectModule module = module("shop", null);
        write(module, "demo/Customer.java", """
            package demo;
            public class Customer {
                private String name;
                public int length() { return getName().length(); }
            }
            """);

        final CompiledSources compiled = adapter.compile(List.of(module), List.of(), List.of(), target);

        assertThat(compiled.report().lombok()).isEqualTo(LombokUse.NONE);
        assertThat(compiled.report().uncompilableMethods()).containsExactly("demo.Customer#length");
    }

    private ProjectModule module(final String artifact, final String release) {
        final Path directory = project.resolve(artifact);
        return new ProjectModule(ArtifactCoordinate.parse("com.example:" + artifact + ":1.0"), directory,
            List.of(directory.resolve("src/main/java")), List.of(directory.resolve("src/main/resources")),
            directory.resolve("target/classes"), release, "UTF-8", "jar");
    }

    private static void write(final ProjectModule module, final String relative, final String content)
            throws IOException {
        final Path file = module.sourceRoots().getFirst().resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static void resource(final ProjectModule module, final String relative, final String content)
            throws IOException {
        final Path file = module.resourceRoots().getFirst().resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static Path lombok() throws URISyntaxException {
        return Path.of(lombok.Getter.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }
}
