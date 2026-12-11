package de.kimmlingen.dddlens.adapter.out.java.sources;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.jdt.core.compiler.CompilationProgress;
import org.eclipse.jdt.internal.compiler.batch.Main;

/**
 * Runs the Eclipse compiler with the options of dddlens: no annotation processors, class files despite errors,
 * parameter names and debug information, and an XML log. Without Lombok it runs in this process; with Lombok in a
 * process of its own that loads the Lombok agent.
 */
class EcjCompiler {

    /** Highest language level used when a project names none. */
    static final String DEFAULT_RELEASE = "25";

    private final Duration timeout;

    /**
     * Creates the compiler.
     *
     * @param timeout time limit of a compiler process
     */
    EcjCompiler(final Duration timeout) {
        this.timeout = timeout;
    }

    /**
     * Compiles in this process.
     *
     * @param job what to compile
     * @return {@code true} if the compiler ran; errors in the sources do not count
     */
    boolean compile(final Job job) {
        final StringWriter out = new StringWriter();
        final Main main = new Main(new PrintWriter(out), new PrintWriter(out), false, null,
            WorkProgress.listened() ? new Progress(WorkProgress.current()) : null);
        main.compile(job.arguments().toArray(String[]::new));
        return Files.isRegularFile(job.log());
    }

    /**
     * Passes the progress of the compiler on: the number of compilation units, how many are left and the file being
     * compiled.
     */
    static final class Progress extends CompilationProgress {

        private final WorkProgress receiver;
        private int total;
        private String item;

        Progress(final WorkProgress receiver) {
            this.receiver = receiver;
        }

        @Override
        public void begin(final int remainingWork) {
            total = Math.max(0, remainingWork);
            receiver.worked(0, total, null);
        }

        @Override
        public void done() {
            receiver.worked(total, total, null);
        }

        @Override
        public boolean isCanceled() {
            return Thread.currentThread().isInterrupted();
        }

        @Override
        public void setTaskName(final String name) {
            item = file(name);
        }

        @Override
        public void worked(final int workIncrement, final int remainingWork) {
            final int done = Math.max(0, total - remainingWork);
            receiver.worked(Math.min(done, total), total, item);
        }

        /** The name of the file a task of the compiler names, without its folders. */
        static String file(final String task) {
            if (task == null) {
                return null;
            }
            final String name = task.strip().replace('\\', '/');
            final int slash = name.lastIndexOf('/');
            return slash < 0 ? name : name.substring(slash + 1);
        }
    }

    /**
     * Compiles in a process of its own with the Lombok agent.
     *
     * @param job    what to compile
     * @param lombok the Lombok archive of the project
     * @return {@code true} if the process ended in time and wrote its log
     */
    boolean compileWithAgent(final Job job, final Path lombok) {
        final Path arguments = job.log().resolveSibling("compiler-arguments.txt");
        try {
            Files.createDirectories(arguments.getParent());
            Files.writeString(arguments, argumentFile(job.arguments()), StandardCharsets.UTF_8);
        } catch (final IOException e) {
            return false;
        }
        // the class path of a large project exceeds the length of a command line under Windows: the compiler reads
        // its arguments from a file
        final List<String> command = new ArrayList<>(List.of(java(), "-javaagent:" + lombok + "=ECJ", "-cp",
            codeSource(Main.class).toString(), Main.class.getName(), "@" + arguments));
        return run(command, job.log().resolveSibling("compiler-process.log")) && Files.isRegularFile(job.log());
    }

    /**
     * Writes arguments in the form of an argument file of the Eclipse compiler: one argument per line, in quotes,
     * with {@code /} as separator of paths.
     *
     * @param arguments the arguments
     * @return the content of the file
     */
    static String argumentFile(final List<String> arguments) {
        final StringBuilder content = new StringBuilder();
        for (final String argument : arguments) {
            content.append('"').append(argument.replace('\\', '/')).append('"').append('\n');
        }
        return content.toString();
    }

    /**
     * Writes delomboked copies of source folders.
     *
     * @param lombok    the Lombok archive of the project
     * @param source    source folder
     * @param target    folder for the copies
     * @param classpath class path of the project
     * @param encoding  encoding of the sources
     * @return {@code true} if delombok ended in time and wrote the folder
     */
    boolean delombok(final Path lombok, final Path source, final Path target, final List<Path> classpath,
            final String encoding) {
        final List<String> command = new ArrayList<>(List.of(java(), "-jar", lombok.toString(), "delombok",
            source.toString(), "-d", target.toString(), "-e", encoding, "-c", join(classpath)));
        return run(command, target.resolveSibling(target.getFileName() + ".log")) && Files.isDirectory(target);
    }

    private boolean run(final List<String> command, final Path output) {
        try {
            Files.createDirectories(output.getParent());
            final Process process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(output.toFile()).start();
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return false;
            }
            // Errors in the sources end the compiler with a code other than 0; whether it worked shows in its files.
            return true;
        } catch (final IOException e) {
            return false;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DddlensException(DddlensException.COMPILATION_FAILED, "compiling the sources was interrupted",
                e);
        }
    }

    /**
     * Arguments of one compilation.
     *
     * @param release   language level
     * @param encoding  encoding of the sources
     * @param classpath class path
     * @param sources   source folders
     * @param output    folder for all class files
     * @param log       XML log to write
     */
    record Job(String release, String encoding, List<Path> classpath, List<Path> sources, Path output, Path log) {

        /**
         * Copies the lists.
         *
         * @param release   level
         * @param encoding  encoding
         * @param classpath class path
         * @param sources   source folders
         * @param output    output folder
         * @param log       log file
         */
        Job {
            classpath = List.copyOf(classpath);
            sources = List.copyOf(sources);
        }

        /**
         * Command line of the compiler.
         *
         * @return the arguments
         */
        List<String> arguments() {
            final List<String> arguments = new ArrayList<>(List.of("--release", release, "-proc:none",
                "-proceedOnError", "-parameters", "-g", "-nowarn", "-encoding", encoding, "-d", output.toString(),
                "-log", log.toString()));
            if (!classpath.isEmpty()) {
                arguments.add("-cp");
                arguments.add(join(classpath));
            }
            sources.forEach(source -> arguments.add(source.toString()));
            return arguments;
        }
    }

    private static String join(final List<Path> paths) {
        return String.join(File.pathSeparator, paths.stream().map(Path::toString).toList());
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private static Path codeSource(final Class<?> type) {
        try {
            return Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (final URISyntaxException e) {
            throw new DddlensException(DddlensException.COMPILATION_FAILED,
                "cannot locate the Eclipse compiler: " + e.getMessage(), e);
        }
    }
}
