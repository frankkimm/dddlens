package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.AddPart;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.AssignPartClass;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.ChangePart;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.InsertRule;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveClassEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemovePart;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.RemoveRule;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.ReplaceRule;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.SetAccess;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.SetProcessMessage;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange.UpsertClassEntry;
import de.kimmlingen.dddlens.domain.correction.PartSpec;
import de.kimmlingen.dddlens.domain.correction.RuleSpec;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.error.Mark;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.SequenceNode;

/**
 * Changes single entries of a configuration as text: the entry of a type under {@code classes}, the rules under
 * {@code rules}, the parts under {@code partitions} and their lists of classes, the access of port methods under
 * {@code diagrams.useCases.access}. Everything outside the changed entry stays byte for byte, including comments, line
 * endings and the last line. New entries take the indent and list marker of the entry before them.
 */
final class YamlTextEditor {

    private static final String CLASSES = "classes";
    private static final String PARTITIONS = "partitions";
    private static final String RULES = "rules";
    private static final String NAME = "name";
    private static final String CLASS = "class";
    private static final String DEFAULT_ITEM = "  - ";

    private final String text;
    private final String eol;
    private final int[] lineStarts;
    private final MappingNode root;
    private final String basePackage;

    private YamlTextEditor(final String text) {
        this.text = text;
        this.eol = text.contains("\r\n") ? "\r\n" : "\n";
        this.lineStarts = lineStarts(text);
        final LoaderOptions options = new LoaderOptions();
        options.setProcessComments(false);
        final Node node = new Yaml(options).compose(new StringReader(text));
        if (node != null && !(node instanceof MappingNode)) {
            throw new IllegalArgumentException("The configuration is no mapping of keys.");
        }
        this.root = (MappingNode) node;
        this.basePackage = scalarValue(value(root, "basePackage")).orElse("");
    }

    /**
     * Applies a change to the text of a configuration.
     *
     * @param text   the configuration
     * @param change the change
     * @return the changed text; the same text if there is nothing to change
     * @throws IllegalArgumentException if the text is no YAML mapping or the change does not fit, e.g. an unknown
     *                                  part
     * @throws org.yaml.snakeyaml.error.YAMLException if the text is no valid YAML
     */
    static String apply(final String text, final ConfigurationChange change) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        final List<Edit> edits = switch (change) {
            case UpsertClassEntry upsert -> editor.upsert(upsert);
            case RemoveClassEntry remove -> editor.remove(remove.type());
            case AssignPartClass part -> editor.assignPart(part);
            case InsertRule rule -> editor.insertRule(rule);
            case ReplaceRule rule -> editor.replaceRule(rule);
            case RemoveRule rule -> editor.removeRule(rule);
            case AddPart part -> editor.addPart(part);
            case ChangePart part -> editor.changePart(part);
            case RemovePart part -> editor.removePart(part);
            case SetAccess access -> editor.setAccess(access);
            case SetProcessMessage message -> editor.setProcessMessage(message);
        };
        return editor.carryOut(edits);
    }

    // ---- sections ------------------------------------------------------------------------------------------------

    /**
     * Sets a top-level section to a mapping of plain lines; a missing section goes before another key, or at the end.
     *
     * @param text   the file
     * @param key    the section, e.g. {@code ui}
     * @param lines  its lines without indent, e.g. {@code recording: true}
     * @param before the key the new section goes before; at the end if it is missing
     * @return the changed text
     */
    static String setSection(final String text, final String key, final List<String> lines, final String before) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        final String eol = editor.eol;
        final String block = key + ":" + eol + "  " + String.join(eol + "  ", lines);
        final Optional<NodeTuple> existing = tuple(editor.root, key);
        if (existing.isPresent()) {
            final int from = editor.offset(existing.get().getKeyNode().getStartMark());
            final int to = editor.end(existing.get().getValueNode());
            return editor.carryOut(List.of(new Edit(from, to, block)));
        }
        final Optional<NodeTuple> next = tuple(editor.root, before);
        if (next.isPresent()) {
            final int at = editor.lineStarts[editor.commentStart(next.get().getKeyNode().getStartMark().getLine())];
            return editor.carryOut(List.of(new Edit(at, at, block + eol)));
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return editor.carryOut(List.of(new Edit(text.length(), text.length(), separator + block + eol)));
    }

    /**
     * Sets a top-level key to a scalar, or removes it; a missing key goes before another key, or at the end.
     *
     * @param text   the file
     * @param key    the key, e.g. {@code checkouts}
     * @param value  the value as YAML, e.g. a quoted string; {@code null} removes the key
     * @param before the key a new one goes before; at the end if it is missing
     * @return the changed text
     */
    static String setScalar(final String text, final String key, final String value, final String before) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        final String eol = editor.eol;
        final Optional<NodeTuple> existing = tuple(editor.root, key);
        if (existing.isPresent()) {
            final int from = editor.offset(existing.get().getKeyNode().getStartMark());
            final int to = editor.end(existing.get().getValueNode());
            if (value != null) {
                return editor.carryOut(List.of(new Edit(from, to, key + ": " + value)));
            }
            // the whole line goes, with its line break
            final int lineEnd = text.indexOf('\n', to);
            return editor.carryOut(List.of(new Edit(from, lineEnd < 0 ? text.length() : lineEnd + 1, "")));
        }
        if (value == null) {
            return text;
        }
        final Optional<NodeTuple> next = tuple(editor.root, before);
        if (next.isPresent()) {
            final int at = editor.lineStarts[editor.commentStart(next.get().getKeyNode().getStartMark().getLine())];
            return editor.carryOut(List.of(new Edit(at, at, key + ": " + value + eol)));
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return editor.carryOut(List.of(new Edit(text.length(), text.length(), separator + key + ": " + value + eol)));
    }

    /**
     * Appends items to a top-level block list, in the indent of its last item; comments and everything else stay.
     *
     * @param text  the file
     * @param key   the list, e.g. {@code applications}
     * @param items the items, each as its lines without the dash, e.g. {@code name: shop}
     * @return the changed text
     * @throws IllegalArgumentException if the file has no such block list with at least one item
     */
    static String appendItems(final String text, final String key, final List<List<String>> items) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        final Node list = value(editor.root, key);
        if (!(list instanceof SequenceNode sequence) || sequence.getValue().isEmpty()
            || sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            throw new IllegalArgumentException("the file has no block list " + key);
        }
        final Node last = sequence.getValue().getLast();
        final String prefix = text.substring(editor.lineStarts[last.getStartMark().getLine()],
            editor.offset(last.getStartMark()));
        final String dash = prefix.isBlank() ? DEFAULT_ITEM : prefix;
        final String indent = " ".repeat(dash.length());
        final StringBuilder block = new StringBuilder();
        for (final List<String> item : items) {
            block.append(editor.eol).append(dash).append(String.join(editor.eol + indent, item));
        }
        final int at = editor.lineEnd(editor.lastLine(last));
        return editor.carryOut(List.of(new Edit(at, at, block.toString())));
    }

    /**
     * Removes the items of a top-level block list whose key {@code name} has one of some values, with their lines;
     * the list keeps at least one item.
     *
     * @param text  the file
     * @param key   the list, e.g. {@code applications}
     * @param names values of {@code name} of the items to remove
     * @return the changed text
     * @throws IllegalArgumentException if the list would become empty or an item is missing
     */
    static String removeItems(final String text, final String key, final List<String> names) {
        String changed = text;
        for (final String name : names) {
            final YamlTextEditor editor = new YamlTextEditor(changed);
            final Node list = value(editor.root, key);
            if (!(list instanceof SequenceNode sequence) || sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
                throw new IllegalArgumentException("the file has no block list " + key);
            }
            final Node item = sequence.getValue().stream()
                .filter(each -> each instanceof MappingNode mapping
                    && scalarValue(value(mapping, NAME)).filter(name::equals).isPresent())
                .findFirst().orElseThrow(() -> new IllegalArgumentException("no item " + name + " in " + key));
            if (sequence.getValue().size() == 1) {
                throw new IllegalArgumentException("the list " + key + " would become empty");
            }
            changed = editor.carryOut(List.of(editor.removeItem(sequence, item)));
        }
        return changed;
    }

    /**
     * Sets a scalar value in an item of a block list, found by its {@code name}: an existing value is replaced, a
     * missing key is added after a given key of the item, or at its end. Comments and the order of the other keys
     * stay.
     *
     * @param text  the file
     * @param key   the list, e.g. {@code applications}
     * @param name  value of {@code name} of the item
     * @param field the key to set, e.g. {@code commit}
     * @param value the value, already written as YAML scalar
     * @param after key after which a missing key is added, e.g. {@code directory}; {@code null} for the end
     * @return the changed text
     * @throws IllegalArgumentException if the list or the item is missing or the item is no block mapping
     */
    static String setItemValue(final String text, final String key, final String name, final String field,
            final String value, final String after) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        final Node list = value(editor.root, key);
        if (!(list instanceof SequenceNode sequence) || sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            throw new IllegalArgumentException("the file has no block list " + key);
        }
        final MappingNode item = sequence.getValue().stream()
            .filter(each -> each instanceof MappingNode mapping
                && scalarValue(value(mapping, NAME)).filter(name::equals).isPresent())
            .map(MappingNode.class::cast).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("no item " + name + " in " + key));
        if (item.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            throw new IllegalArgumentException("the item " + name + " of " + key + " is no block mapping");
        }
        final Optional<NodeTuple> existing = tuple(item, field);
        if (existing.isPresent()) {
            final Node node = existing.get().getValueNode();
            return editor.carryOut(List.of(new Edit(editor.offset(node.getStartMark()), editor.end(node), value)));
        }
        final NodeTuple anchor = after == null ? null : tuple(item, after).orElse(null);
        final NodeTuple last = anchor != null ? anchor : item.getValue().getLast();
        final int column = item.getValue().getFirst().getKeyNode().getStartMark().getColumn();
        // after the line of the key, so that a comment behind it stays with it
        final int at = editor.lineEnd(editor.lineOf(editor.end(last.getValueNode())));
        return editor.carryOut(List.of(new Edit(at, at, editor.eol + " ".repeat(column) + field + ": " + value)));
    }

    /**
     * Sets a key of a top-level block mapping to a scalar, or removes it; a missing key goes after the last entry,
     * in the indent of the first. Comments and everything else stay.
     *
     * @param text    the file
     * @param section the mapping, e.g. {@code deployments}
     * @param field   the key in it
     * @param value   the value as YAML; {@code null} removes the key
     * @return the changed text
     * @throws IllegalArgumentException if the file has no such block mapping
     */
    static String setSectionValue(final String text, final String section, final String field, final String value) {
        final YamlTextEditor editor = new YamlTextEditor(text);
        if (!(value(editor.root, section) instanceof MappingNode mapping) || mapping.getValue().isEmpty()
            || mapping.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            throw new IllegalArgumentException("the file has no block mapping " + section);
        }
        final Optional<NodeTuple> existing = tuple(mapping, field);
        if (existing.isPresent()) {
            final int from = editor.offset(existing.get().getKeyNode().getStartMark());
            final int to = editor.end(existing.get().getValueNode());
            if (value != null) {
                return editor.carryOut(List.of(new Edit(from, to, field + ": " + value)));
            }
            // the whole line goes, with its indent and line break
            final int lineStart = editor.lineStarts[editor.lineOf(from)];
            final int lineEnd = text.indexOf('\n', to);
            return editor.carryOut(List.of(new Edit(lineStart, lineEnd < 0 ? text.length() : lineEnd + 1, "")));
        }
        if (value == null) {
            return text;
        }
        final int column = mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn();
        final int at = editor.lineEnd(editor.lineOf(editor.end(mapping.getValue().getLast().getValueNode())));
        return editor.carryOut(List.of(new Edit(at, at, editor.eol + " ".repeat(column) + field + ": " + value)));
    }

    // ---- single assignments --------------------------------------------------------------------------------------

    private List<Edit> upsert(final UpsertClassEntry change) {
        final String flow = flowEntry(change);
        final Node classes = value(root, CLASSES);
        final Optional<MappingNode> existing = classEntry(classes, change.type());
        if (existing.isPresent()) {
            final MappingNode entry = existing.get();
            if (entry.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
                return List.of(new Edit(offset(entry.getStartMark()), offset(entry.getEndMark()), flow));
            }
            final String indent = " ".repeat(entry.getStartMark().getColumn());
            final List<String> lines = parts(change);
            return List.of(new Edit(offset(entry.getStartMark()), blockEnd(entry), String.join(eol + indent, lines)));
        }
        final String item = flow + (change.comment() == null ? "" : "  # " + change.comment().strip());
        if (classes instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
            return List.of(append(sequence, item));
        }
        final Optional<NodeTuple> key = tuple(root, CLASSES);
        if (key.isPresent()) {
            final int keyColumn = key.get().getKeyNode().getStartMark().getColumn();
            return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                CLASSES + ":" + eol + " ".repeat(keyColumn) + DEFAULT_ITEM + item));
        }
        final String section = CLASSES + ":" + eol + DEFAULT_ITEM + item;
        final Optional<NodeTuple> rules = tuple(root, RULES);
        if (rules.isPresent()) {
            final int at = lineEnd(lastLine(rules.get().getValueNode()));
            return List.of(new Edit(at, at, eol + eol + section));
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return List.of(new Edit(text.length(), text.length(), separator + (text.isEmpty() ? "" : eol) + section
            + eol));
    }

    private List<Edit> remove(final TypeRef type) {
        final Node classes = value(root, CLASSES);
        final MappingNode entry = classEntry(classes, type).orElseThrow(() -> new IllegalArgumentException(
            "The configuration has no single assignment of " + type.qualifiedName() + "."));
        final SequenceNode sequence = (SequenceNode) classes;
        if (sequence.getValue().size() == 1) {
            final NodeTuple key = tuple(root, CLASSES).orElseThrow();
            return List.of(new Edit(offset(key.getKeyNode().getStartMark()), end(sequence), CLASSES + ": []"));
        }
        return List.of(removeItem(sequence, entry));
    }

    private Optional<MappingNode> classEntry(final Node classes, final TypeRef type) {
        if (!(classes instanceof SequenceNode sequence)) {
            return Optional.empty();
        }
        for (final Node item : sequence.getValue()) {
            if (item instanceof MappingNode mapping
                && scalarValue(value(mapping, CLASS)).filter(name -> names(name, type)).isPresent()) {
                return Optional.of(mapping);
            }
        }
        return Optional.empty();
    }

    private String flowEntry(final UpsertClassEntry change) {
        return "{ " + String.join(", ", parts(change)) + " }";
    }

    private List<String> parts(final UpsertClassEntry change) {
        final List<String> parts = new ArrayList<>();
        parts.add(CLASS + ": " + YamlConfigurationWriterAdapter.scalar(relative(change.type().qualifiedName())));
        final List<String> roles = change.roles().stream().map(Role::name).toList();
        parts.add("role: " + (change.ignore() || roles.isEmpty() ? "IGNORE" : roles.size() == 1 ? roles.getFirst()
            : "[" + String.join(", ", roles) + "]"));
        for (final Map.Entry<String, String> detail : change.details().entrySet()) {
            final String value = "aggregate".equals(detail.getKey()) ? relative(detail.getValue()) : detail.getValue();
            parts.add(detail.getKey() + ": " + YamlConfigurationWriterAdapter.scalar(value));
        }
        return parts;
    }

    // ---- access of port methods ----------------------------------------------------------------------------------

    private List<Edit> setAccess(final SetAccess change) {
        final Node diagrams = value(root, "diagrams");
        final Node useCases = diagrams instanceof MappingNode mapping ? value(mapping, "useCases") : null;
        final Node access = useCases instanceof MappingNode mapping ? value(mapping, "access") : null;
        final MappingNode existing = access instanceof SequenceNode sequence ? sequence.getValue().stream()
            .filter(item -> item instanceof MappingNode mapping
                && scalarValue(value(mapping, "method")).filter(change.method()::equals).isPresent())
            .map(MappingNode.class::cast).findFirst().orElse(null) : null;
        // the settings of the entry after the change
        String methodAccess = existing == null ? null : scalarValue(value(existing, "access")).orElse(null);
        final Map<String, String> tables = new LinkedHashMap<>();
        if (existing != null && value(existing, "tables") instanceof MappingNode known) {
            known.getValue().forEach(tuple -> scalarValue(tuple.getValueNode()).ifPresent(setting ->
                scalarValue(tuple.getKeyNode()).ifPresent(table -> tables.put(table, setting))));
        }
        if (change.table() == null) {
            methodAccess = change.access();
        } else if (change.access() == null) {
            tables.remove(change.table());
        } else {
            tables.put(change.table(), change.access());
        }
        final String entry = methodAccess == null && tables.isEmpty() ? null : accessEntry(change.method(),
            methodAccess, tables);
        if (existing != null) {
            final SequenceNode sequence = (SequenceNode) access;
            if (entry != null) {
                return List.of(new Edit(offset(existing.getStartMark()), existing.getFlowStyle()
                    == DumperOptions.FlowStyle.FLOW ? offset(existing.getEndMark()) : blockEnd(existing), entry));
            }
            if (sequence.getValue().size() > 1) {
                return List.of(removeItem(sequence, existing));
            }
            final NodeTuple key = tuple((MappingNode) useCases, "access").orElseThrow();
            return List.of(new Edit(offset(key.getKeyNode().getStartMark()), end(sequence), "access: []"));
        }
        if (entry == null) {
            return List.of();
        }
        if (access instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
            return List.of(append(sequence, entry));
        }
        if (useCases instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !mapping.getValue().isEmpty()) {
            final String indent = " ".repeat(mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn());
            final Optional<NodeTuple> key = tuple(mapping, "access");
            if (key.isPresent()) {
                return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                    "access:" + eol + indent + DEFAULT_ITEM + entry));
            }
            final int at = lineEnd(lastLine(mapping));
            return List.of(new Edit(at, at, eol + indent + "access:" + eol + indent + DEFAULT_ITEM
                + entry));
        }
        if (useCases instanceof MappingNode || useCases instanceof SequenceNode) {
            throw new IllegalArgumentException("diagrams.useCases is no block mapping; the access cannot be added");
        }
        if (diagrams instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !mapping.getValue().isEmpty()) {
            final String indent = " ".repeat(mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn());
            final String inner = indent + indent;
            final Optional<NodeTuple> key = tuple(mapping, "useCases");
            if (key.isPresent()) {
                // short form true/false: it becomes the switch of the detailed form
                final String enabled = scalarValue(key.get().getValueNode()).map(value -> inner + "enabled: " + value
                    + eol).orElse("");
                return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                    "useCases:" + eol + enabled + inner + "access:" + eol + inner + DEFAULT_ITEM
                        + entry));
            }
            final int at = lineEnd(lastLine(mapping));
            return List.of(new Edit(at, at, eol + indent + "useCases:" + eol + inner + "access:" + eol + inner
                + DEFAULT_ITEM + entry));
        }
        if (diagrams != null) {
            throw new IllegalArgumentException("diagrams is no block mapping; the access cannot be added");
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return List.of(new Edit(text.length(), text.length(), separator + (text.isEmpty() ? "" : eol) + "diagrams:"
            + eol + "  useCases:" + eol + "    access:" + eol + "      - " + entry + eol));
    }

    private List<Edit> setProcessMessage(final SetProcessMessage change) {
        final String entry = "{ message: " + YamlConfigurationWriterAdapter.scalar(change.message()) + ", "
            + (change.contract() == null || change.contract().isBlank() ? "channel: "
                + YamlConfigurationWriterAdapter.scalar(change.channel().strip()) : "contract: "
                + YamlConfigurationWriterAdapter.scalar(change.contract().strip())) + " }";
        final Node processes = value(root, "processes");
        final Node messages = processes instanceof MappingNode mapping ? value(mapping, "messages") : null;
        if (messages instanceof SequenceNode sequence) {
            final Optional<MappingNode> existing = sequence.getValue().stream()
                .filter(item -> item instanceof MappingNode mapping && scalarValue(value(mapping, "message"))
                    .filter(change.message()::equals).isPresent())
                .map(MappingNode.class::cast).findFirst();
            if (existing.isPresent()) {
                return List.of(new Edit(offset(existing.get().getStartMark()), existing.get().getFlowStyle()
                    == DumperOptions.FlowStyle.FLOW ? offset(existing.get().getEndMark()) : blockEnd(existing.get()),
                    entry));
            }
            if (!sequence.getValue().isEmpty()) {
                return List.of(append(sequence, entry));
            }
        }
        if (processes instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !mapping.getValue().isEmpty()) {
            final String indent = " ".repeat(mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn());
            final Optional<NodeTuple> key = tuple(mapping, "messages");
            if (key.isPresent()) {
                return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                    "messages:" + eol + indent + DEFAULT_ITEM + entry));
            }
            final int at = lineEnd(lastLine(mapping));
            return List.of(new Edit(at, at, eol + indent + "messages:" + eol + indent + DEFAULT_ITEM + entry));
        }
        if (processes != null) {
            throw new IllegalArgumentException("processes is no block mapping; the message cannot be added");
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return List.of(new Edit(text.length(), text.length(), separator + (text.isEmpty() ? "" : eol) + "processes:"
            + eol + "  messages:" + eol + "    - " + entry + eol));
    }

    private static String accessEntry(final String method, final String access, final Map<String, String> tables) {
        final List<String> parts = new ArrayList<>();
        parts.add("method: " + YamlConfigurationWriterAdapter.scalar(method));
        if (access != null) {
            parts.add("access: " + access);
        }
        if (!tables.isEmpty()) {
            parts.add("tables: { " + String.join(", ", tables.entrySet().stream()
                .map(table -> YamlConfigurationWriterAdapter.scalar(table.getKey()) + ": " + table.getValue())
                .toList()) + " }");
        }
        return "{ " + String.join(", ", parts) + " }";
    }

    // ---- rules ---------------------------------------------------------------------------------------------------

    private List<Edit> insertRule(final InsertRule change) {
        final String entry = "{ " + String.join(", ", ruleParts(change.rule())) + " }"
            + (change.comment() == null ? "" : "  # " + change.comment().strip());
        final Node rules = value(root, RULES);
        if (rules instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
            final List<Node> items = sequence.getValue();
            if (change.position() >= items.size()) {
                return List.of(append(sequence, entry));
            }
            final Node before = items.get(Math.max(0, change.position()));
            if (sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
                final int at = offset(before.getStartMark());
                return List.of(new Edit(at, at, entry + ", "));
            }
            final int line = before.getStartMark().getLine();
            final String prefix = text.substring(lineStarts[line], offset(before.getStartMark()));
            final int at = lineStarts[commentStart(line)];
            return List.of(new Edit(at, at, (prefix.isBlank() ? DEFAULT_ITEM : prefix) + entry + eol));
        }
        final Optional<NodeTuple> key = tuple(root, RULES);
        if (key.isPresent()) {
            final int keyColumn = key.get().getKeyNode().getStartMark().getColumn();
            return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                RULES + ":" + eol + " ".repeat(keyColumn) + DEFAULT_ITEM + entry));
        }
        final String section = RULES + ":" + eol + DEFAULT_ITEM + entry + eol;
        final Optional<NodeTuple> classes = tuple(root, CLASSES);
        if (classes.isPresent()) {
            final int at = lineStarts[commentStart(classes.get().getKeyNode().getStartMark().getLine())];
            return List.of(new Edit(at, at, section + eol));
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return List.of(new Edit(text.length(), text.length(), separator + (text.isEmpty() ? "" : eol) + section));
    }

    private List<Edit> replaceRule(final ReplaceRule change) {
        final Node item = rule(change.index());
        if (item instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW) {
            final String indent = " ".repeat(mapping.getStartMark().getColumn());
            return List.of(new Edit(offset(mapping.getStartMark()), blockEnd(mapping),
                String.join(eol + indent, ruleParts(change.rule()))));
        }
        return List.of(new Edit(offset(item.getStartMark()), offset(item.getEndMark()),
            "{ " + String.join(", ", ruleParts(change.rule())) + " }"));
    }

    private List<Edit> removeRule(final RemoveRule change) {
        final Node item = rule(change.index());
        final SequenceNode sequence = (SequenceNode) value(root, RULES);
        if (sequence.getValue().size() == 1) {
            final NodeTuple key = tuple(root, RULES).orElseThrow();
            return List.of(new Edit(offset(key.getKeyNode().getStartMark()), end(sequence), RULES + ": []"));
        }
        return List.of(removeItem(sequence, item));
    }

    private Node rule(final int index) {
        if (!(value(root, RULES) instanceof SequenceNode sequence) || index < 0
            || index >= sequence.getValue().size()) {
            throw new IllegalArgumentException("The configuration has no rule " + index + ".");
        }
        return sequence.getValue().get(index);
    }

    private static List<String> ruleParts(final RuleSpec rule) {
        final List<String> parts = new ArrayList<>();
        if (rule.id() != null) {
            parts.add("id: " + YamlConfigurationWriterAdapter.scalar(rule.id()));
        }
        parts.add("package: " + YamlConfigurationWriterAdapter.scalar(rule.pattern()));
        if (rule.kind() != null) {
            parts.add("kind: " + YamlConfigurationWriterAdapter.kind(rule.kind()));
        }
        if (rule.nameSuffix() != null) {
            parts.add("nameSuffix: " + YamlConfigurationWriterAdapter.scalar(rule.nameSuffix()));
        }
        if (rule.supertype() != null) {
            parts.add("supertype: " + YamlConfigurationWriterAdapter.scalar(rule.supertype()));
        }
        final List<String> roles = rule.roles().stream().map(Role::name).toList();
        parts.add("role: " + (rule.ignore() || roles.isEmpty() ? "IGNORE" : roles.size() == 1 ? roles.getFirst()
            : "[" + String.join(", ", roles) + "]"));
        if (rule.priority() != 0) {
            parts.add("priority: " + rule.priority());
        }
        if (rule.query()) {
            parts.add("query: true");
        }
        return parts;
    }

    /** The first line of the comment block right above a line, or the line itself. */
    private int commentStart(final int line) {
        int first = line;
        while (first > 0) {
            final String previous = text.substring(lineStarts[first - 1], lineStarts[first]).strip();
            if (!previous.startsWith("#")) {
                break;
            }
            first--;
        }
        return first;
    }

    // ---- declaring parts -----------------------------------------------------------------------------------------

    private List<Edit> addPart(final AddPart change) {
        final PartSpec part = change.part();
        final Node partitions = value(root, PARTITIONS);
        if (partitions instanceof SequenceNode sequence && !sequence.getValue().isEmpty()) {
            final Node last = sequence.getValue().getLast();
            if (sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW
                || last instanceof MappingNode mapping && mapping.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
                return List.of(append(sequence, "{ " + String.join(", ", partParts(part)) + " }"));
            }
            final int line = last.getStartMark().getLine();
            final String prefix = text.substring(lineStarts[line], offset(last.getStartMark()));
            final String indent = " ".repeat(last.getStartMark().getColumn());
            final int at = lineEnd(lastLine(last));
            return List.of(new Edit(at, at, eol + (prefix.isBlank() ? DEFAULT_ITEM : prefix)
                + String.join(eol + indent, partParts(part))));
        }
        final String section = PARTITIONS + ":" + eol + DEFAULT_ITEM + String.join(eol + "    ", partParts(part));
        final Optional<NodeTuple> key = tuple(root, PARTITIONS);
        if (key.isPresent()) {
            return List.of(new Edit(offset(key.get().getKeyNode().getStartMark()), end(key.get().getValueNode()),
                section));
        }
        final String separator = text.isEmpty() || text.endsWith("\n") ? "" : eol;
        return List.of(new Edit(text.length(), text.length(), separator + (text.isEmpty() ? "" : eol) + section
            + eol));
    }

    private List<Edit> changePart(final ChangePart change) {
        final MappingNode part = part(change.name());
        final List<Edit> edits = new ArrayList<>();
        final PartSpec spec = change.part();
        if (!spec.name().equals(change.name())) {
            final Node name = value(part, NAME);
            edits.add(new Edit(offset(name.getStartMark()), offset(name.getEndMark()),
                YamlConfigurationWriterAdapter.scalar(spec.name())));
            if (value(root, "contextRelations") instanceof SequenceNode relations) {
                for (final Node relation : relations.getValue()) {
                    if (relation instanceof MappingNode mapping) {
                        for (final String side : List.of("from", "to")) {
                            final Node end = value(mapping, side);
                            if (scalarValue(end).filter(change.name()::equals).isPresent()) {
                                edits.add(new Edit(offset(end.getStartMark()), offset(end.getEndMark()),
                                    YamlConfigurationWriterAdapter.scalar(spec.name())));
                            }
                        }
                    }
                }
            }
        }
        setValue(part, "packages", spec.packages().isEmpty() ? null : list(spec.packages()), edits);
        setValue(part, "description", spec.description() == null ? null
            : YamlConfigurationWriterAdapter.scalar(spec.description()), edits);
        return edits;
    }

    private List<Edit> removePart(final RemovePart change) {
        final MappingNode part = part(change.name());
        final SequenceNode sequence = (SequenceNode) value(root, PARTITIONS);
        if (sequence.getValue().size() == 1) {
            final NodeTuple key = tuple(root, PARTITIONS).orElseThrow();
            return List.of(new Edit(offset(key.getKeyNode().getStartMark()), end(sequence), PARTITIONS + ": []"));
        }
        return List.of(removeItem(sequence, part));
    }

    private MappingNode part(final String name) {
        if (value(root, PARTITIONS) instanceof SequenceNode sequence) {
            for (final Node item : sequence.getValue()) {
                if (item instanceof MappingNode mapping
                    && scalarValue(value(mapping, NAME)).filter(name::equals).isPresent()) {
                    return mapping;
                }
            }
        }
        throw new IllegalArgumentException("The configuration has no part " + name + ".");
    }

    /**
     * Sets, replaces or removes the value of a key of a mapping; a new key comes after the last one, in the style of
     * the mapping.
     */
    private void setValue(final MappingNode mapping, final String key, final String value, final List<Edit> edits) {
        final Optional<NodeTuple> tuple = tuple(mapping, key);
        final boolean flow = mapping.getFlowStyle() == DumperOptions.FlowStyle.FLOW;
        if (tuple.isPresent()) {
            final Node old = tuple.get().getValueNode();
            if (value != null) {
                edits.add(new Edit(offset(old.getStartMark()), end(old), value));
            } else if (flow) {
                final int index = mapping.getValue().indexOf(tuple.get());
                edits.add(index > 0 ? new Edit(end(mapping.getValue().get(index - 1).getValueNode()), end(old), "")
                    : new Edit(offset(tuple.get().getKeyNode().getStartMark()),
                        offset(mapping.getValue().get(1).getKeyNode().getStartMark()), ""));
            } else {
                edits.add(new Edit(lineStarts[tuple.get().getKeyNode().getStartMark().getLine()],
                    lineEndWithBreak(lastLine(old)), ""));
            }
            return;
        }
        if (value == null) {
            return;
        }
        if (flow) {
            int at = offset(mapping.getEndMark()) - 1;
            while (at > 0 && text.charAt(at - 1) == ' ') {
                at--;
            }
            edits.add(new Edit(at, at, ", " + key + ": " + value));
            return;
        }
        final String indent = " ".repeat(mapping.getValue().getFirst().getKeyNode().getStartMark().getColumn());
        final int at = lineEnd(lastLine(mapping.getValue().getLast().getValueNode()));
        edits.add(new Edit(at, at, eol + indent + key + ": " + value));
    }

    private static List<String> partParts(final PartSpec part) {
        final List<String> parts = new ArrayList<>();
        parts.add(NAME + ": " + YamlConfigurationWriterAdapter.scalar(part.name()));
        if (part.common()) {
            parts.add("kind: shared-kernel");
        }
        if (part.description() != null) {
            parts.add("description: " + YamlConfigurationWriterAdapter.scalar(part.description()));
        }
        if (!part.packages().isEmpty() || part.modules().isEmpty()) {
            parts.add("packages: " + list(part.packages()));
        }
        if (!part.modules().isEmpty()) {
            parts.add("modules: " + list(part.modules()));
        }
        return parts;
    }

    private static String list(final List<String> values) {
        return "[" + String.join(", ", values.stream().map(YamlConfigurationWriterAdapter::scalar).toList()) + "]";
    }

    // ---- parts ---------------------------------------------------------------------------------------------------

    private List<Edit> assignPart(final AssignPartClass change) {
        final Node partitions = value(root, PARTITIONS);
        if (!(partitions instanceof SequenceNode sequence)) {
            throw new IllegalArgumentException("The configuration has no parts.");
        }
        final List<Edit> edits = new ArrayList<>();
        boolean found = false;
        for (final Node item : sequence.getValue()) {
            if (!(item instanceof MappingNode part)) {
                continue;
            }
            final boolean target = scalarValue(value(part, NAME)).filter(change.part()::equals).isPresent();
            found |= target;
            final Node classes = value(part, CLASSES);
            final Optional<Node> listed = classes instanceof SequenceNode list ? list.getValue().stream()
                .filter(node -> scalarValue(node).filter(name -> names(name, change.type())).isPresent())
                .findFirst() : Optional.empty();
            if (target && listed.isEmpty()) {
                edits.add(addToPart(part, classes, YamlConfigurationWriterAdapter.scalar(relative(
                    change.type().qualifiedName()))));
            } else if (!target && listed.isPresent()) {
                final SequenceNode list = (SequenceNode) classes;
                edits.add(list.getValue().size() == 1 && list.getFlowStyle() == DumperOptions.FlowStyle.FLOW
                    ? new Edit(offset(list.getStartMark()), offset(list.getEndMark()), "[]")
                    : list.getValue().size() == 1 ? removeKey(part, CLASSES) : removeItem(list, listed.get()));
            }
        }
        if (!found) {
            throw new IllegalArgumentException("The configuration has no part " + change.part() + ".");
        }
        return edits;
    }

    private Edit addToPart(final MappingNode part, final Node classes, final String name) {
        if (classes instanceof SequenceNode list && list.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            final int close = offset(list.getEndMark()) - 1;
            return new Edit(close, close, (list.getValue().isEmpty() ? "" : ", ") + name);
        }
        if (classes instanceof SequenceNode list && !list.getValue().isEmpty()) {
            return append(list, name);
        }
        if (part.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            int at = offset(part.getEndMark()) - 1;
            while (at > 0 && text.charAt(at - 1) == ' ') {
                at--;
            }
            return new Edit(at, at, ", " + CLASSES + ": [" + name + "]");
        }
        final String indent = " ".repeat(part.getValue().getFirst().getKeyNode().getStartMark().getColumn());
        if (classes != null) {
            final NodeTuple key = tuple(part, CLASSES).orElseThrow();
            return new Edit(offset(key.getKeyNode().getStartMark()), end(key.getValueNode()), CLASSES + ": [" + name
                + "]");
        }
        final int at = lineEnd(lastLine(part.getValue().getLast().getValueNode()));
        return new Edit(at, at, eol + indent + CLASSES + ": [" + name + "]");
    }

    private Edit removeKey(final MappingNode mapping, final String key) {
        final NodeTuple tuple = tuple(mapping, key).orElseThrow();
        final int from = lineStarts[tuple.getKeyNode().getStartMark().getLine()];
        final int to = lineEndWithBreak(lastLine(tuple.getValueNode()));
        return new Edit(from, to, "");
    }

    // ---- lists ---------------------------------------------------------------------------------------------------

    /** Appends an item to a non-empty list with the indent and marker of its last item. */
    private Edit append(final SequenceNode sequence, final String item) {
        final Node last = sequence.getValue().getLast();
        if (sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            final int close = offset(sequence.getEndMark()) - 1;
            return new Edit(close, close, ", " + item);
        }
        final int lastStart = offset(last.getStartMark());
        final String prefix = text.substring(lineStarts[last.getStartMark().getLine()], lastStart);
        final int at = lineEnd(lastLine(last));
        return new Edit(at, at, eol + (prefix.isBlank() ? DEFAULT_ITEM : prefix) + item);
    }

    /** Removes an item of a list with more than one item: its lines in a block list, the item and a comma in flow. */
    private Edit removeItem(final SequenceNode sequence, final Node item) {
        final List<Node> items = sequence.getValue();
        final int index = items.indexOf(item);
        if (sequence.getFlowStyle() == DumperOptions.FlowStyle.FLOW) {
            return index < items.size() - 1
                ? new Edit(offset(item.getStartMark()), offset(items.get(index + 1).getStartMark()), "")
                : new Edit(end(items.get(index - 1)), end(item), "");
        }
        return new Edit(lineStarts[item.getStartMark().getLine()], lineEndWithBreak(lastLine(item)), "");
    }

    // ---- names ---------------------------------------------------------------------------------------------------

    private boolean names(final String name, final TypeRef type) {
        return name.equals(type.qualifiedName())
            || !basePackage.isEmpty() && (basePackage + "." + name).equals(type.qualifiedName());
    }

    private String relative(final String qualified) {
        return !basePackage.isEmpty() && qualified.startsWith(basePackage + ".")
            ? qualified.substring(basePackage.length() + 1) : qualified;
    }

    // ---- nodes and positions -------------------------------------------------------------------------------------

    private static Optional<NodeTuple> tuple(final MappingNode mapping, final String key) {
        if (mapping == null) {
            return Optional.empty();
        }
        return mapping.getValue().stream()
            .filter(tuple -> scalarValue(tuple.getKeyNode()).filter(key::equals).isPresent()).findFirst();
    }

    private static Node value(final MappingNode mapping, final String key) {
        return tuple(mapping, key).map(NodeTuple::getValueNode).orElse(null);
    }

    private static Optional<String> scalarValue(final Node node) {
        return node instanceof ScalarNode scalar ? Optional.of(scalar.getValue()) : Optional.empty();
    }

    /** The line of the last character of a node; for a block mapping the line of its last value. */
    private int lastLine(final Node node) {
        if (node instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !mapping.getValue().isEmpty()) {
            return lastLine(mapping.getValue().getLast().getValueNode());
        }
        if (node instanceof SequenceNode sequence && sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !sequence.getValue().isEmpty()) {
            return lastLine(sequence.getValue().getLast());
        }
        final Mark end = node.getEndMark();
        // the end of a node lies after its last character; at column 0 that character ended the line before
        return end.getColumn() == 0 && end.getLine() > 0 ? end.getLine() - 1 : end.getLine();
    }

    /** End of a block mapping without the line break after it. */
    private int blockEnd(final MappingNode entry) {
        return end(entry.getValue().getLast().getValueNode());
    }

    /** End of a node, without a line break or indent that block nodes take with them. */
    private int end(final Node node) {
        if (node instanceof MappingNode mapping && mapping.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !mapping.getValue().isEmpty()) {
            return end(mapping.getValue().getLast().getValueNode());
        }
        if (node instanceof SequenceNode sequence && sequence.getFlowStyle() != DumperOptions.FlowStyle.FLOW
            && !sequence.getValue().isEmpty()) {
            return end(sequence.getValue().getLast());
        }
        int at = offset(node.getEndMark());
        while (at > 0 && (text.charAt(at - 1) == '\n' || text.charAt(at - 1) == '\r' || text.charAt(at - 1) == ' ')
            && at > offset(node.getStartMark())) {
            at--;
        }
        return at;
    }

    /** Offset of the end of a line, before its line break. */
    private int lineEnd(final int line) {
        int at = line + 1 < lineStarts.length ? lineStarts[line + 1] : text.length();
        if (at > 0 && at <= text.length() && at > lineStarts[line] && text.charAt(at - 1) == '\n') {
            at--;
        }
        if (at > lineStarts[line] && text.charAt(at - 1) == '\r') {
            at--;
        }
        return at;
    }

    /** Offset of the start of the next line, after the line break of a line. */
    private int lineEndWithBreak(final int line) {
        return line + 1 < lineStarts.length ? lineStarts[line + 1] : text.length();
    }

    /** Number of the line of an offset. */
    private int lineOf(final int offset) {
        int line = 0;
        while (line + 1 < lineStarts.length && lineStarts[line + 1] <= offset) {
            line++;
        }
        return line;
    }

    private int offset(final Mark mark) {
        final int start = lineStarts[Math.min(mark.getLine(), lineStarts.length - 1)];
        return text.offsetByCodePoints(start, Math.min(mark.getColumn(), text.codePointCount(start, text.length())));
    }

    private static int[] lineStarts(final String text) {
        final List<Integer> starts = new ArrayList<>(List.of(0));
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                starts.add(i + 1);
            }
        }
        return starts.stream().mapToInt(Integer::intValue).toArray();
    }

    private String carryOut(final List<Edit> edits) {
        final StringBuilder result = new StringBuilder(text);
        edits.stream().sorted(Comparator.comparingInt(Edit::from).reversed())
            .forEach(edit -> result.replace(edit.from(), edit.to(), edit.replacement()));
        return result.toString();
    }

    /** A replacement of a range of the text. */
    private record Edit(int from, int to, String replacement) {
    }
}
