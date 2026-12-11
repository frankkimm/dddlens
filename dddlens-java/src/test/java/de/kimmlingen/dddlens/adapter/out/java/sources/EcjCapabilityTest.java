package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.io.IOException;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import org.eclipse.jdt.internal.compiler.tool.EclipseCompiler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the abilities of the Eclipse compiler that the source adapter relies on: the language level of dddlens,
 * class files despite missing types, and Lombok through its agent or through delombok.
 */
@DisplayName("Eclipse compiler")
class EcjCapabilityTest {

    @TempDir
    private Path work;

    @Test
    @DisplayName("compiles sealed types, records and record patterns at language level 25")
    void shouldCompileLanguageLevel25() throws IOException {
        write("demo/Shapes.java", """
            package demo;
            public sealed interface Shapes permits Shapes.Circle, Shapes.Square {
                record Circle(double r) implements Shapes {}
                record Square(double a) implements Shapes {}
                static double area(Shapes shape) {
                    return switch (shape) {
                        case Circle(double r) -> Math.PI * r * r;
                        case Square(double a) -> a * a;
                    };
                }
            }
            """);

        final List<Diagnostic<? extends JavaFileObject>> problems = compile(List.of("--release", "25"));

        assertThat(problems).noneMatch(problem -> problem.getKind() == Diagnostic.Kind.ERROR);
        assertThat(work.resolve("classes/demo/Shapes$Circle.class")).exists();
    }

    @Test
    @DisplayName("writes class files despite missing types and names each missing type with file and line")
    void shouldCompileDespiteMissingTypes() throws IOException {
        write("demo/Order.java", """
            package demo;
            import demo.api.OrdersApi;
            public class Order implements OrdersApi {
                private Generated generated;
                public int count() { return 1; }
            }
            """);

        final List<Diagnostic<? extends JavaFileObject>> problems = compile(List.of("--release", "25"));

        assertThat(work.resolve("classes/demo/Order.class")).exists();
        assertThat(problems).anySatisfy(problem -> {
            assertThat(problem.getMessage(null)).contains("Generated");
            assertThat(problem.getSource().getName()).endsWith("Order.java");
            assertThat(problem.getLineNumber()).isEqualTo(4);
        });
        assertThat(problems).anySatisfy(problem -> assertThat(problem.getMessage(null)).contains("demo.api"));
    }

    @Test
    @DisplayName("generates the members of Lombok with its agent in a compiler process")
    void shouldGenerateLombokMembersWithAgent() throws Exception {
        writeLombokSource();

        final Process process = new ProcessBuilder(java(), "-javaagent:" + jar(lombok.Getter.class) + "=ECJ",
            "-jar", jar(EclipseCompiler.class).toString(), "--release", "21", "-proceedOnError", "-nowarn",
            "-cp", jar(lombok.Getter.class).toString(), "-d", work.resolve("classes").toString(),
            "-log", work.resolve("problems.xml").toString(), work.resolve("src").toString())
            .redirectErrorStream(true).redirectOutput(work.resolve("compiler.log").toFile()).start();

        assertThat(process.waitFor(2, TimeUnit.MINUTES)).isTrue();
        assertThat(methods()).contains("getName", "builder");
        assertThat(Files.readString(work.resolve("problems.xml"))).doesNotContain("UndefinedMethod");
    }

    @Test
    @DisplayName("falls back to delombok, whose sources compile without Lombok")
    void shouldCompileDelombokedSources() throws Exception {
        writeLombokSource();

        final Process process = new ProcessBuilder(java(), "-jar", jar(lombok.Getter.class).toString(), "delombok",
            work.resolve("src").toString(), "-d", work.resolve("delombok").toString(), "-c",
            jar(lombok.Getter.class).toString())
            .redirectErrorStream(true).redirectOutput(work.resolve("delombok.log").toFile()).start();
        assertThat(process.waitFor(2, TimeUnit.MINUTES)).isTrue();

        final List<Diagnostic<? extends JavaFileObject>> problems = compile(work.resolve("delombok"),
            List.of("--release", "21", "-proc:none", "-cp", jar(lombok.Getter.class).toString()));

        assertThat(problems).noneMatch(problem -> problem.getKind() == Diagnostic.Kind.ERROR);
        assertThat(methods()).contains("getName", "builder");
    }

    private void writeLombokSource() throws IOException {
        write("demo/Customer.java", """
            package demo;
            @lombok.Getter
            @lombok.Builder
            public class Customer {
                private final String name;
                public int length() { return getName().length(); }
            }
            """);
    }

    private List<String> methods() throws IOException {
        final List<String> names = new ArrayList<>();
        final byte[] bytes = Files.readAllBytes(work.resolve("classes/demo/Customer.class"));
        final String text = new String(bytes, StandardCharsets.ISO_8859_1);
        for (final String name : List.of("getName", "builder", "length")) {
            if (text.contains(name)) {
                names.add(name);
            }
        }
        return names;
    }

    private List<Diagnostic<? extends JavaFileObject>> compile(final List<String> options) throws IOException {
        return compile(work.resolve("src"), options);
    }

    private List<Diagnostic<? extends JavaFileObject>> compile(final Path sources, final List<String> options)
            throws IOException {
        final JavaCompiler compiler = new EclipseCompiler();
        final DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        Files.createDirectories(work.resolve("classes"));
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null,
                StandardCharsets.UTF_8); Stream<Path> paths = Files.walk(sources)) {
            final List<Path> javaFiles = paths.filter(path -> path.toString().endsWith(".java")).toList();
            final List<String> arguments = new ArrayList<>(options);
            arguments.addAll(List.of("-proceedOnError", "-nowarn", "-d", work.resolve("classes").toString()));
            compiler.getTask(new StringWriter(), files, diagnostics, arguments, null,
                files.getJavaFileObjectsFromPaths(javaFiles)).call();
        }
        return diagnostics.getDiagnostics();
    }

    private void write(final String relative, final String content) throws IOException {
        final Path file = work.resolve("src").resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private static Path jar(final Class<?> type) throws URISyntaxException {
        return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
    }
}
