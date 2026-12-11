package de.kimmlingen.dddlens.application.exploration.service;

import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import de.kimmlingen.dddlens.domain.frontend.FrontendComponent;
import de.kimmlingen.dddlens.domain.frontend.FrontendService;
import de.kimmlingen.dddlens.domain.frontend.SourceLocation;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds where code is declared: the line of a type in its source file, and the file and line of a component or
 * service of a frontend read in the last run, in the folder of the frontend.
 */
public class SourceLocationService {

    /**
     * Where a component or service of a frontend is declared.
     *
     * @param file the source file
     * @param line the line of the declaration, from 1
     */
    public record Located(Path file, int line) {

        /**
         * Validates the components.
         *
         * @param file not {@code null}
         * @param line at least 1
         */
        public Located {
            Objects.requireNonNull(file, "file");
            if (line < 1) {
                throw new IllegalArgumentException("line must be at least 1");
            }
        }
    }

    /**
     * Tells whether the name is a frontend read in the last run.
     *
     * @param snapshot the open workspace
     * @param name     the name
     * @return whether a frontend of that name was read
     */
    public boolean isFrontend(final WorkspaceSnapshot snapshot, final String name) {
        return read(snapshot, name).isPresent();
    }

    /**
     * Finds a component or service of a frontend.
     *
     * @param snapshot the open workspace
     * @param frontend the name of the frontend
     * @param element  the class name of the component or service
     * @return where it is declared; empty if the frontend, the element or the folder of the frontend is unknown
     */
    public Optional<Located> locate(final WorkspaceSnapshot snapshot, final String frontend, final String element) {
        final Optional<AnalysedFrontend> read = read(snapshot, frontend);
        final Optional<Path> directory = snapshot.workspace().frontends().stream()
            .filter(entry -> entry.name().equals(frontend)).findFirst()
            .map(entry -> entry.project(snapshot.workspace().checkouts()));
        if (read.isEmpty() || directory.isEmpty()) {
            return Optional.empty();
        }
        return source(read.get(), element)
            .map(source -> new Located(directory.get().resolve(source.file()).normalize(), Math.max(1,
                source.line())));
    }

    /**
     * Finds the line that declares a type: the first line with {@code class}, {@code interface}, {@code enum},
     * {@code record} or {@code @interface} followed by its simple name, outside of comments that begin a line.
     *
     * @param text the source file
     * @param type the binary or qualified name of the type, e.g. {@code com.example.Order$Line}
     * @return the line, from 1; 1 if there is none
     */
    public static int declarationLine(final String text, final String type) {
        return declarationLine(text, type, 1);
    }

    /**
     * Finds the line that declares a type, as {@link #declarationLine(String, String)}, e.g. the class of a component
     * below its decorator.
     *
     * @param text      the source file
     * @param type      the name of the type
     * @param otherwise the line to take if there is no declaration
     * @return the line, from 1
     */
    public static int declarationLine(final String text, final String type, final int otherwise) {
        final String simple = type.substring(Math.max(type.lastIndexOf('.'), type.lastIndexOf('$')) + 1);
        final Pattern declaration = Pattern.compile("(?:\\bclass|\\binterface|\\benum|\\brecord|@interface)\\s+"
            + Pattern.quote(simple) + "\\b");
        final String[] lines = text.split("\\R", -1);
        for (int index = 0; index < lines.length; index++) {
            final String stripped = lines[index].strip();
            if (stripped.startsWith("//") || stripped.startsWith("*") || stripped.startsWith("/*")) {
                continue;
            }
            final Matcher matcher = declaration.matcher(lines[index]);
            if (matcher.find()) {
                return index + 1;
            }
        }
        return otherwise;
    }

    private static Optional<SourceLocation> source(final AnalysedFrontend frontend, final String element) {
        final Optional<SourceLocation> component = frontend.frontend().components().stream()
            .filter(candidate -> candidate.name().equals(element) && !candidate.external())
            .map(FrontendComponent::source).filter(Objects::nonNull).findFirst();
        return component.isPresent() ? component : frontend.frontend().services().stream()
            .filter(candidate -> candidate.name().equals(element)).map(FrontendService::source)
            .filter(Objects::nonNull).findFirst();
    }

    private static Optional<AnalysedFrontend> read(final WorkspaceSnapshot snapshot, final String name) {
        final List<AnalysedFrontend> frontends = snapshot.system() == null ? List.of() : snapshot.system().frontends();
        return frontends.stream().filter(frontend -> frontend.name().equals(name) && frontend.read()).findFirst();
    }
}
