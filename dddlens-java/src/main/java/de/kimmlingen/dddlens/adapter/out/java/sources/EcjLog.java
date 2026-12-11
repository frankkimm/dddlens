package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Reads the XML log of the Eclipse compiler ({@code -log <file>.xml}): every compiled source with its class files
 * and problems.
 *
 * @param sources compiled sources in the order of the log
 */
record EcjLog(List<Source> sources) {

    /** Category of syntax errors in the compiler ({@code IProblem.CAT_SYNTAX}). */
    static final String SYNTAX_CATEGORY = "20";

    /**
     * Copies the list.
     *
     * @param sources sources; {@code null} becomes empty
     */
    EcjLog {
        sources = sources == null ? List.of() : List.copyOf(sources);
    }

    /**
     * A compiled source file.
     *
     * @param path        absolute path of the source
     * @param packageName package with dots, empty for the default package
     * @param classFiles  absolute paths of the written class files
     * @param problems    errors of this source
     */
    record Source(Path path, String packageName, List<Path> classFiles, List<Problem> problems) {

        /**
         * Copies the lists.
         *
         * @param path        path; required
         * @param packageName package or {@code null} for the default package
         * @param classFiles  class files or {@code null}
         * @param problems    problems or {@code null}
         */
        Source {
            packageName = packageName == null ? "" : packageName;
            classFiles = classFiles == null ? List.of() : List.copyOf(classFiles);
            problems = problems == null ? List.of() : List.copyOf(problems);
        }

        /**
         * Name of the primary type: package and file name without {@code .java}.
         *
         * @return qualified name
         */
        String primaryType() {
            final String file = path.getFileName().toString();
            final String simple = file.endsWith(".java") ? file.substring(0, file.length() - ".java".length()) : file;
            return packageName.isEmpty() ? simple : packageName + "." + simple;
        }

        /**
         * Whether the source could not be parsed.
         *
         * @return {@code true} with a syntax error
         */
        boolean syntaxError() {
            return problems.stream().anyMatch(problem -> SYNTAX_CATEGORY.equals(problem.category()));
        }
    }

    /**
     * An error of the compiler.
     *
     * @param id        symbolic id, e.g. {@code UndefinedType}
     * @param category  numeric category
     * @param line      line in the source
     * @param message   message of the compiler
     * @param arguments arguments of the message, e.g. the name of a missing type
     */
    record Problem(String id, String category, int line, String message, List<String> arguments) {

        /**
         * Copies the list.
         *
         * @param id        id
         * @param category  category
         * @param line      line
         * @param message   message
         * @param arguments arguments or {@code null}
         */
        Problem {
            arguments = arguments == null ? List.of() : List.copyOf(arguments);
        }
    }

    /**
     * Reads a log; errors only, warnings and infos are ignored.
     *
     * @param file the XML log
     * @return the log
     * @throws IOException if the file cannot be read or parsed
     */
    static EcjLog read(final Path file) throws IOException {
        final Document document;
        try (InputStream in = Files.newInputStream(file)) {
            final InputSource input = new InputSource(in);
            document = builder().parse(input);
        } catch (final SAXException | ParserConfigurationException e) {
            throw new IOException("cannot read the log of the compiler " + file + ": " + e.getMessage(), e);
        }
        final List<Source> sources = new ArrayList<>();
        final NodeList sourceNodes = document.getElementsByTagName("source");
        for (int i = 0; i < sourceNodes.getLength(); i++) {
            final Element source = (Element) sourceNodes.item(i);
            if (source.getAttribute("path").isEmpty()) {
                continue;
            }
            final List<Path> classFiles = new ArrayList<>();
            final NodeList classNodes = source.getElementsByTagName("classfile");
            for (int j = 0; j < classNodes.getLength(); j++) {
                classFiles.add(Path.of(((Element) classNodes.item(j)).getAttribute("path")));
            }
            final List<Problem> problems = new ArrayList<>();
            final NodeList problemNodes = source.getElementsByTagName("problem");
            for (int j = 0; j < problemNodes.getLength(); j++) {
                final Element problem = (Element) problemNodes.item(j);
                if ("ERROR".equals(problem.getAttribute("severity"))) {
                    problems.add(problem(problem));
                }
            }
            sources.add(new Source(Path.of(source.getAttribute("path")),
                source.getAttribute("package").replace('\\', '.').replace('/', '.'), classFiles, problems));
        }
        return new EcjLog(sources);
    }

    private static Problem problem(final Element problem) {
        final NodeList messages = problem.getElementsByTagName("message");
        final String message = messages.getLength() == 0 ? ""
            : ((Element) messages.item(0)).getAttribute("value");
        final List<String> arguments = new ArrayList<>();
        final NodeList argumentNodes = problem.getElementsByTagName("argument");
        for (int k = 0; k < argumentNodes.getLength(); k++) {
            arguments.add(((Element) argumentNodes.item(k)).getAttribute("value"));
        }
        int line;
        try {
            line = Integer.parseInt(problem.getAttribute("line"));
        } catch (final NumberFormatException e) {
            line = 0;
        }
        return new Problem(problem.getAttribute("id"), problem.getAttribute("categoryID"), line, message, arguments);
    }

    private static DocumentBuilder builder() throws ParserConfigurationException {
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setExpandEntityReferences(false);
        factory.setNamespaceAware(false);
        return factory.newDocumentBuilder();
    }
}
