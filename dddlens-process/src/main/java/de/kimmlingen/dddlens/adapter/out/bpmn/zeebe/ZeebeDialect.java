package de.kimmlingen.dddlens.adapter.out.bpmn.zeebe;

import de.kimmlingen.dddlens.domain.process.ProcessElement;
import de.kimmlingen.dddlens.domain.process.ProcessParts.ProcessMessage;
import de.kimmlingen.dddlens.domain.process.Work;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.ProcessModelExtension;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The dialect of the Zeebe engine (Camunda 8): the job type, retries, task and execution listeners and assignment of
 * a step, the called process and decision, the correlation key of a message, and the variables the input and output
 * mappings, scripts and FEEL expressions read and write. Expressions are not evaluated; a job type given as an
 * expression makes the step dynamic.
 */
public class ZeebeDialect implements ProcessModelExtension {

    /** Identifier of the extension. */
    public static final String ID = "process-zeebe";

    /** Namespace of the extension elements of Zeebe. */
    public static final String NAMESPACE = "http://camunda.org/schema/zeebe/1.0";

    /** A text in quotes; possessive and unrolled, so that long texts, e.g. prompts, do not exhaust the stack. */
    private static final Pattern STRING = Pattern.compile("\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\"");

    private static final Pattern NAME = Pattern.compile("(?<![\\w.])([A-Za-z_][A-Za-z0-9_]*)(\\s*\\()?");

    private static final Set<String> KEYWORDS = Set.of("and", "or", "not", "true", "false", "null", "if", "then",
        "else", "for", "in", "return", "some", "every", "satisfies", "between", "instance", "of", "function",
        "item", "date", "time", "duration");

    /**
     * Creates the dialect.
     */
    public ZeebeDialect() {
        // nothing to prepare
    }

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.PROCESS_MODEL);
    }

    /** {@inheritDoc}. */
    @Override
    public Set<String> namespaces() {
        return Set.of(NAMESPACE);
    }

    /** {@inheritDoc}. */
    @Override
    public ProcessElement read(final ProcessElement element, final List<ExtensionElement> extensions,
            final Consumer<String> notes) {
        String workType = null;
        String retries = null;
        final List<Work.Companion> companions = new ArrayList<>();
        Work.Assignment assignment = null;
        String calledProcess = null;
        String decision = null;
        final Set<String> reads = new LinkedHashSet<>();
        final Set<String> writes = new LinkedHashSet<>();
        for (final ExtensionElement extension : extensions) {
            switch (extension.name()) {
                case "taskDefinition" -> {
                    workType = extension.attribute("type");
                    retries = extension.attribute("retries");
                    if (workType == null || workType.isBlank() || "=?".equals(workType.strip())) {
                        notes.accept("the job type is empty");
                        workType = null;
                    }
                    if (retries != null && retries.isBlank()) {
                        notes.accept("the retries are empty");
                    }
                    reads.addAll(variables(workType));
                }
                case "taskListeners", "executionListeners" -> {
                    for (final ExtensionElement listener : extension.children()) {
                        final String type = listener.attribute("type");
                        if (type == null || type.isBlank()) {
                            notes.accept("a listener has no job type");
                        } else {
                            companions.add(new Work.Companion(listener.attribute("eventType"), type));
                        }
                    }
                }
                case "assignmentDefinition" -> {
                    assignment = new Work.Assignment(extension.attribute("assignee"),
                        extension.attribute("candidateGroups"), extension.attribute("candidateUsers"));
                    reads.addAll(variables(extension.attribute("assignee")));
                    reads.addAll(variables(extension.attribute("candidateGroups")));
                }
                case "calledElement" -> calledProcess = extension.attribute("processId");
                case "calledDecision" -> {
                    decision = extension.attribute("decisionId");
                    addName(writes, extension.attribute("resultVariable"));
                }
                case "script" -> {
                    reads.addAll(variables(extension.attribute("expression")));
                    addName(writes, extension.attribute("resultVariable"));
                }
                case "ioMapping" -> mappings(extension, reads, writes);
                case "properties" -> extension.all("property").forEach(property -> {
                    if (property.attribute("name") == null || property.attribute("name").isBlank()) {
                        notes.accept("a property without name");
                    }
                });
                default -> {
                    // forms, headers and further settings carry nothing dddlens shows
                }
            }
        }
        ProcessElement result = element;
        if (workType != null || !companions.isEmpty() || assignment != null || retries != null) {
            result = result.withWork(new Work(workType, workType != null && workType.strip().startsWith("="),
                retries, companions, assignment));
        }
        return result.withDetails(calledProcess, decision, reads, writes);
    }

    /** {@inheritDoc}. */
    @Override
    public ProcessMessage readMessage(final ProcessMessage message, final List<ExtensionElement> extensions,
            final Consumer<String> notes) {
        for (final ExtensionElement extension : extensions) {
            if ("subscription".equals(extension.name())) {
                final String key = extension.attribute("correlationKey");
                if (key == null || key.isBlank()) {
                    notes.accept("the correlation key is empty");
                }
                return new ProcessMessage(message.id(), message.name(), key);
            }
        }
        return message;
    }

    /** {@inheritDoc}. */
    @Override
    public Set<String> variables(final String expression) {
        if (expression == null || !expression.strip().startsWith("=")) {
            return Set.of();
        }
        final String code = STRING.matcher(expression.strip().substring(1)).replaceAll(" ");
        final Set<String> result = new LinkedHashSet<>();
        final Matcher matcher = NAME.matcher(code);
        while (matcher.find()) {
            final String name = matcher.group(1);
            if (matcher.group(2) == null && !KEYWORDS.contains(name)) {
                result.add(name);
            }
        }
        return result;
    }

    private void mappings(final ExtensionElement mapping, final Set<String> reads, final Set<String> writes) {
        for (final ExtensionElement child : mapping.children()) {
            final String source = child.attribute("source");
            final String target = child.attribute("target");
            if ("input".equals(child.name())) {
                reads.addAll(variables(source));
            } else if ("output".equals(child.name())) {
                addName(writes, target);
            }
        }
    }

    private static void addName(final Set<String> names, final String target) {
        if (target != null && !target.isBlank()) {
            final String name = target.strip();
            final int dot = name.indexOf('.');
            names.add(dot < 0 ? name : name.substring(0, dot));
        }
    }
}
