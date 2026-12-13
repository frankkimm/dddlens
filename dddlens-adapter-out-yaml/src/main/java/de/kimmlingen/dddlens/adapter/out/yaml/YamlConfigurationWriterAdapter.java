package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.analysis.model.ConfigurationDraft;
import de.kimmlingen.dddlens.application.analysis.port.out.ConfigurationWriterPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration.AdaptersConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration.ClassConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration.RuleConfig;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.diagram.OutputFormats;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Writes a configuration as YAML in the form of the hand-written files: fixed order of sections and keys, one rule
 * per line in flow style, comments for the header, the sections and single entries. Empty sections are left out.
 * The text is read back with {@link YamlConfigurationAdapter} and compared with the draft before the file is stored;
 * an existing configuration is never replaced.
 */
public class YamlConfigurationWriterAdapter implements ConfigurationWriterPort {

    /** The outbound ports directly below application, part of the default {@code application..port.out..}. */
    private static final String LAYER_BEFORE_PART_PORTS = "application.port.out..";

    /** Longest line before a rule is wrapped. */
    static final int LINE_LENGTH = 120;

    private static final Pattern PLAIN = Pattern.compile("[A-Za-z0-9_.$/*-]+");

    private static final Set<String> RESERVED = Set.of("true", "false", "yes", "no", "on", "off", "null", "~", "y",
        "n");

    private static final Map<TypeKind, String> KINDS = Map.of(TypeKind.CLASS, "class", TypeKind.ABSTRACT_CLASS,
        "abstract", TypeKind.INTERFACE, "interface", TypeKind.RECORD, "record", TypeKind.ENUM, "enum",
        TypeKind.ANNOTATION, "annotation");

    private final YamlConfigurationAdapter reader = new YamlConfigurationAdapter();

    /**
     * {@inheritDoc}.
     */
    @Override
    public void write(final ConfigurationDraft draft, final Path file) {
        Objects.requireNonNull(draft, "draft");
        final boolean proposal = isProposal(file);
        if (!proposal && Files.exists(file)) {
            throw exists(file);
        }
        final String text = text(draft);
        final Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            if (file.toAbsolutePath().getParent() != null) {
                Files.createDirectories(file.toAbsolutePath().getParent());
            }
            Files.writeString(temporary, text, StandardCharsets.UTF_8);
            check(draft.configuration(), reader.load(temporary), file);
            if (proposal) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } else {
                // Without REPLACE_EXISTING the move fails if the file appeared in the meantime.
                Files.move(temporary, file);
            }
        } catch (final FileAlreadyExistsException e) {
            throw exists(file);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write " + file + ": " + e.getMessage(),
                e);
        } finally {
            try {
                Files.deleteIfExists(temporary);
            } catch (final IOException e) {
                // The temporary file stays; it does not hide the outcome of writing.
            }
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public void removeProposal(final Path file) {
        if (!isProposal(file)) {
            throw new IllegalArgumentException("not a proposal file: " + file);
        }
        try {
            Files.deleteIfExists(file);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot delete " + file, e);
        }
    }

    /**
     * The text of a draft.
     *
     * @param draft the configuration with its comments
     * @return the YAML text with line feeds
     */
    String text(final ConfigurationDraft draft) {
        final DddlensConfiguration configuration = draft.configuration();
        final List<String> lines = new ArrayList<>();
        draft.header().forEach(line -> lines.add(comment("", line)));
        lines.add("version: " + configuration.version());
        lines.add("basePackage: " + scalar(configuration.basePackage()));
        if (configuration.conventions().profile() != null) {
            lines.add("profile: " + scalar(configuration.conventions().profile()));
        }
        scope(configuration, draft, lines);
        if (configuration.heuristics().inheritRoleToSubtypes()) {
            lines.add("");
            lines.add("heuristics:");
            lines.add("  inheritRoleToSubtypes: true");
        }
        if (!configuration.rules().isEmpty()) {
            lines.add("");
            lines.add("rules:");
            for (final RuleConfig rule : configuration.rules()) {
                section(draft.ruleSections().get(rule.id()), lines);
                entry(draft.ruleComments().get(rule.id()), rule(rule), lines);
            }
        }
        if (!configuration.classes().isEmpty()) {
            lines.add("");
            lines.add("classes:");
            for (final ClassConfig entry : configuration.classes()) {
                section(draft.classSections().get(entry.className()), lines);
                entry(draft.classComments().get(entry.className()), single(entry), lines);
            }
        }
        adapters(configuration.adapters(), configuration.conventions().holds(Convention.DIAGRAM_DEFAULTS), lines);
        partitions(draft, lines);
        if (!(configuration.conventions().holds(Convention.DIAGRAM_DEFAULTS) && configuration.adapters() != null
            && configuration.diagrams().adapters() && configuration.diagrams().sequences())) {
            // otherwise the convention diagramDefaults switches both on
            diagrams(configuration.diagrams(), lines);
        }
        output(configuration.output(), lines);
        if (!draft.commented().isEmpty()) {
            lines.add("");
            draft.commented().forEach(line -> lines.add(line.isEmpty() ? "#" : "# " + line));
        }
        return String.join("\n", lines) + "\n";
    }

    /**
     * Packages or Maven modules proposed as bounded contexts, each with its reason as comment; a common part as shared
     * kernel.
     */
    private static void partitions(final ConfigurationDraft draft, final List<String> lines) {
        if (draft.partitions().isEmpty()) {
            return;
        }
        lines.add("");
        lines.add("partitionKind: bounded-context");
        lines.add("partitions:");
        for (final var partition : draft.partitions()) {
            lines.add(comment("  ", "proposed by the analysis: " + partition.reason()));
            lines.add("  - name: " + scalar(partition.name()));
            if (partition.common()) {
                lines.add("    kind: shared-kernel");
            }
            final boolean byName = draft.configuration().conventions().holds(Convention.PARTITION_PACKAGES)
                && partition.modules().isEmpty()
                && (".." + segment(partition.name()) + "..").equals(partition.pattern());
            if (byName) {
                continue;
            }
            if (partition.modules().isEmpty()) {
                lines.add("    packages: " + list(List.of(partition.pattern())));
            } else {
                lines.add("    modules: " + list(partition.modules()));
            }
        }
    }

    /**
     * Writes the switches of the adapter and sequence diagrams when one of them is on; other diagram options keep
     * their defaults.
     */
    private static void diagrams(final DddlensConfiguration.DiagramsConfig diagrams, final List<String> lines) {
        if (diagrams == null || !diagrams.adapters() && !diagrams.sequences()) {
            return;
        }
        lines.add("");
        lines.add("diagrams:");
        lines.add("  adapters: " + diagrams.adapters());
        lines.add("  sequences: " + diagrams.sequences());
    }

    /**
     * Writes formats and image sources when they differ from the defaults, so that a choice without images stays
     * one; other output options keep their defaults.
     */
    private static void output(final DddlensConfiguration.OutputConfig output, final List<String> lines) {
        if (output == null) {
            return;
        }
        final boolean formats = !output.formats().equals(OutputFormats.DEFAULT);
        final boolean sources = output.rendersImages() && !output.svg().sources().equals(ImageSettings.DEFAULT_SOURCES);
        if (!formats && !sources && !output.documentation().enabled()) {
            return;
        }
        lines.add("");
        lines.add("output:");
        if (formats) {
            lines.add("  formats: " + list(output.formats()));
        }
        if (sources) {
            lines.add("  svg:");
            lines.add("    sources: " + list(output.svg().sources().stream()
                .map(source -> source.name().toLowerCase(Locale.ROOT)).toList()));
        }
        if (output.documentation().enabled()) {
            lines.add("  documentation:");
            lines.add("    enabled: true");
        }
    }

    private static void scope(final DddlensConfiguration configuration, final ConfigurationDraft draft,
            final List<String> lines) {
        final var scope = configuration.scope();
        lines.add("");
        lines.add("scope:");
        lines.add("  packages: " + list(scope.packages()));
        if (!scope.ignorePackages().isEmpty()) {
            lines.add("  ignorePackages:");
            scope.ignorePackages().forEach(pattern -> lines.add(withComment("    - " + scalar(pattern),
                draft.ignoreComments().get(pattern))));
        }
        if (!scope.ignoreClasses().isEmpty()) {
            lines.add("  ignoreClasses:");
            scope.ignoreClasses().forEach(name -> lines.add("    - " + scalar(name)));
        }
    }

    private static void adapters(final AdaptersConfig adapters, final boolean defaults, final List<String> lines) {
        if (adapters == null || adapters.apiModelPackage() == null && adapters.inPackage() == null
            && adapters.outPackage() == null) {
            return;
        }
        // with the convention diagramDefaults the packages of the hexagonal layout need no entry
        final boolean inByDefault = defaults && (adapters.inPackage() == null
            || YamlConfigurationAdapter.DEFAULT_IN_PACKAGE.equals(adapters.inPackage()));
        final boolean outByDefault = defaults && (adapters.outPackage() == null
            || YamlConfigurationAdapter.DEFAULT_OUT_PACKAGE.equals(adapters.outPackage()));
        final boolean portByDefault = defaults && portByDefault(adapters.portPackage());
        lines.add("");
        if (adapters.apiModelPackage() == null && inByDefault && outByDefault && portByDefault
            && adapters.liquibase() == null) {
            lines.add("adapters: {}   # in adapter.in.. and adapter.out.., ports in application..port.out..");
            return;
        }
        lines.add("adapters:");
        if (adapters.apiModelPackage() != null) {
            lines.add("  apiModelPackage: " + scalar(adapters.apiModelPackage()));
        }
        if (adapters.inPackage() != null && !inByDefault) {
            lines.add("  in:");
            lines.add("    package: " + scalar(adapters.inPackage()));
        }
        if (adapters.outPackage() != null && (!outByDefault || !portByDefault || adapters.liquibase() != null)) {
            lines.add("  out:");
            if (!outByDefault) {
                lines.add("    package: " + scalar(adapters.outPackage()));
            }
            if (adapters.portPackage() != null && !portByDefault) {
                lines.add("    portPackage: " + scalar(adapters.portPackage()));
            }
            if (adapters.liquibase() != null) {
                lines.add("    schema:");
                lines.add("      liquibaseChangelogs: " + scalar(adapters.liquibase()));
            }
        }
    }

    private static void section(final String title, final List<String> lines) {
        if (title != null && !title.isBlank()) {
            lines.add(comment("  ", title));
        }
    }

    private static void entry(final String comment, final List<String> parts, final List<String> lines) {
        if (comment != null && !comment.isBlank()) {
            lines.add(comment("  ", comment));
        }
        lines.addAll(wrap(parts));
    }

    private static List<String> rule(final RuleConfig rule) {
        final List<String> parts = new ArrayList<>();
        parts.add("id: " + scalar(rule.id()));
        parts.add("package: " + scalar(rule.pattern()));
        if (rule.kind() != null) {
            parts.add("kind: " + KINDS.get(rule.kind()));
        }
        if (rule.nameSuffix() != null) {
            parts.add("nameSuffix: " + scalar(rule.nameSuffix()));
        }
        if (rule.supertype() != null) {
            parts.add("supertype: " + scalar(rule.supertype()));
        }
        parts.add("role: " + roles(rule.roles(), rule.ignore()));
        if (rule.priority() != 0) {
            parts.add("priority: " + rule.priority());
        }
        if (rule.query()) {
            parts.add("query: true");
        }
        return parts;
    }

    private static List<String> single(final ClassConfig entry) {
        final List<String> parts = new ArrayList<>();
        parts.add("class: " + scalar(entry.className()));
        parts.add("role: " + roles(entry.roles(), entry.ignore()));
        optional(parts, "identity", entry.identity());
        optional(parts, "identityOf", entry.identityOf());
        optional(parts, "aggregate", entry.aggregate());
        optional(parts, "valueType", entry.valueType());
        optional(parts, "readModel", entry.readModel());
        optionalList(parts, "projectionOf", entry.projectionOf());
        optionalList(parts, "readsFrom", entry.readsFrom());
        optionalList(parts, "writesTo", entry.writesTo());
        if (entry.query()) {
            parts.add("query: true");
        }
        return parts;
    }

    private static void optional(final List<String> parts, final String key, final String value) {
        if (value != null) {
            parts.add(key + ": " + scalar(value));
        }
    }

    private static void optionalList(final List<String> parts, final String key, final List<String> values) {
        if (!values.isEmpty()) {
            parts.add(key + ": " + list(values));
        }
    }

    private static String roles(final List<Role> roles, final boolean ignore) {
        if (ignore || roles.isEmpty()) {
            return "IGNORE";
        }
        return roles.size() == 1 ? roles.getFirst().name() : list(roles.stream().map(Role::name).toList());
    }

    /**
     * Writes an entry in flow style on one line; a longer entry is wrapped after a comma and continued with an
     * indent of six, as in the hand-written files.
     */
    static List<String> wrap(final List<String> parts) {
        final List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder("  - {");
        for (int i = 0; i < parts.size(); i++) {
            final String part = parts.get(i) + (i == parts.size() - 1 ? " }" : ",");
            if (i > 0 && line.length() + 1 + part.length() > LINE_LENGTH) {
                lines.add(line.toString());
                line = new StringBuilder("     ");
            }
            line.append(' ').append(part);
        }
        lines.add(line.toString());
        return lines;
    }

    private static String list(final List<String> values) {
        return "[" + String.join(", ", values.stream().map(YamlConfigurationWriterAdapter::scalar).toList()) + "]";
    }

    /**
     * Returns the name of a kind of type as the configuration writes it.
     *
     * @param kind the kind
     * @return e.g. {@code record}
     */
    static String kind(final TypeKind kind) {
        return KINDS.get(kind);
    }

    /**
     * Writes a value plain where YAML reads it back unchanged, otherwise in double quotes.
     *
     * @param value the value
     * @return the value as YAML scalar
     */
    static String scalar(final String value) {
        if (PLAIN.matcher(value).matches() && !RESERVED.contains(value.toLowerCase(Locale.ROOT))
            && !value.startsWith("-") && !value.startsWith("*")) {
            return value;
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String comment(final String indent, final String text) {
        return indent + "# " + text.strip();
    }

    private static String withComment(final String line, final String comment) {
        return comment == null || comment.isBlank() ? line : line + "  # " + comment.strip();
    }

    private static boolean isProposal(final Path file) {
        return file.getFileName() != null && PROPOSAL_FILE.equals(file.getFileName().toString());
    }

    private static DddlensException exists(final Path file) {
        return new DddlensException(DddlensException.FILE_EXISTS, "Configuration " + file
            + " exists already; dddlens never overwrites a configuration.");
    }

    /**
     * Compares the parts of the configuration the writer writes with what the reader read back.
     */
    private static void check(final DddlensConfiguration expected, final DddlensConfiguration read, final Path file) {
        final boolean same = expected.version() == read.version()
            && expected.basePackage().equals(read.basePackage())
            && expected.scope().equals(read.scope())
            && expected.heuristics().equals(read.heuristics())
            && expected.rules().equals(read.rules())
            && expected.classes().equals(read.classes())
            && sameAdapters(expected.adapters(), read.adapters(),
                expected.conventions().holds(Convention.DIAGRAM_DEFAULTS))
            && expected.conventions().switchedOff().equals(read.conventions().switchedOff())
            && Objects.equals(expected.conventions().profile(), read.conventions().profile());
        if (!same) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "The configuration written to " + file
                + " does not read back as proposed; it was not stored.");
        }
    }

    /**
     * Compares the adapters; with the convention diagramDefaults a package the proposal leaves open reads back as the
     * package of the hexagonal layout.
     */
    private static boolean sameAdapters(final AdaptersConfig expected, final AdaptersConfig read,
            final boolean defaults) {
        if (expected == null || expected.apiModelPackage() == null && expected.inPackage() == null
            && expected.outPackage() == null) {
            return read == null;
        }
        final String outPackage = expected.outPackage();
        return read != null && Objects.equals(expected.apiModelPackage(), read.apiModelPackage())
            && Objects.equals(orDefault(expected.inPackage(), defaults, YamlConfigurationAdapter.DEFAULT_IN_PACKAGE),
                read.inPackage())
            && Objects.equals(orDefault(outPackage, defaults, YamlConfigurationAdapter.DEFAULT_OUT_PACKAGE),
                read.outPackage())
            && Objects.equals(defaults && portByDefault(outPackage == null ? null : expected.portPackage())
                ? YamlConfigurationAdapter.DEFAULT_PORT_PACKAGE : expected.portPackage(), read.portPackage())
            && Objects.equals(outPackage == null ? null : expected.liquibase(), read.liquibase());
    }

    /**
     * Tells whether the default of the outbound ports covers a package: none, the default itself or the ports
     * directly below {@code application}, which the default {@code application..port.out..} includes.
     */
    private static boolean portByDefault(final String portPackage) {
        return portPackage == null || YamlConfigurationAdapter.DEFAULT_PORT_PACKAGE.equals(portPackage)
            || LAYER_BEFORE_PART_PORTS.equals(portPackage);
    }

    private static String orDefault(final String value, final boolean defaults, final String fallback) {
        return value == null && defaults ? fallback : value;
    }

    /**
     * The package a part has by its name: lower case without blanks, hyphens and underscores.
     */
    private static String segment(final String name) {
        return name.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", "");
    }
}
