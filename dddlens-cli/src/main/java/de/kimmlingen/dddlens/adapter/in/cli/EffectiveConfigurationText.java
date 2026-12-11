package de.kimmlingen.dddlens.adapter.in.cli;

import de.kimmlingen.dddlens.application.correction.port.in.EffectiveConfigurationResult.EffectiveConfiguration;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Text of the effective configuration of one application: the entries of the run with their origin ({@code file},
 * {@code convention:<id>}, {@code profile:<name>}), the conventions with switch and effect and the entries of the
 * file a convention covers. Written as YAML with the origin as comment, or as JSON with a field {@code origin}.
 */
final class EffectiveConfigurationText {

    private static final String FILE = "file";

    private EffectiveConfigurationText() {
    }

    /**
     * The effective configuration as YAML.
     *
     * @param effective the effective configuration of the application
     * @return the lines
     */
    static List<String> yaml(final EffectiveConfiguration effective) {
        final List<String> lines = new ArrayList<>();
        lines.add("# effective configuration of " + effective.application() + " (" + effective.configFile() + ")");
        for (final Map.Entry<String, Object> section : tree(effective).entrySet()) {
            yaml(section.getKey(), section.getValue(), "", lines);
        }
        return lines;
    }

    /**
     * The effective configuration as JSON.
     *
     * @param effective the effective configuration of the application
     * @return the JSON object
     */
    static String json(final EffectiveConfiguration effective) {
        final Map<String, Object> object = new LinkedHashMap<>();
        object.put("application", effective.application());
        object.put("configFile", String.valueOf(effective.configFile()));
        object.putAll(tree(effective));
        final StringBuilder out = new StringBuilder();
        json(object, out);
        return out.toString();
    }

    /** The configuration as nested maps and lists; a leaf with an origin is an {@link Origin}. */
    private static Map<String, Object> tree(final EffectiveConfiguration effective) {
        final DddlensConfiguration configuration = effective.configuration();
        final ConventionReport report = configuration.conventions().report();
        final Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("basePackage", new Origin(configuration.basePackage(), FILE));
        final String profile = effective.profile();
        final boolean named = configuration.conventions().profile() != null;
        if (configuration.conventions().holds(Convention.PROFILE_RULES)) {
            tree.put("profile", new Origin(profile == null ? "(none)" : profile, (named ? FILE
                : "convention:" + Convention.PROFILE_RULES.id() + ", recognised") + "; roles of " + effective.profileRoles()
                + " types"));
        }
        tree.put("conventions", conventions(configuration, report));
        final Map<String, Object> scope = new LinkedHashMap<>();
        scope.put("packages", configuration.scope().packages().stream().map(pattern -> new Origin(pattern, FILE))
            .toList());
        scope.put("ignorePackages", configuration.scope().ignorePackages().stream()
            .map(pattern -> new Origin(pattern, origin(report, "scope.ignorePackages", pattern))).toList());
        if (!configuration.scope().ignoreClasses().isEmpty()) {
            scope.put("ignoreClasses", configuration.scope().ignoreClasses().stream()
                .map(name -> new Origin(name, FILE)).toList());
        }
        tree.put("scope", scope);
        tree.put("rules", configuration.rules().stream().map(rule -> new Origin("{ id: " + rule.id() + ", package: "
            + rule.pattern() + (rule.kind() == null ? "" : ", kind: " + rule.kind().name().toLowerCase(Locale.ROOT))
            + (rule.nameSuffix() == null ? "" : ", nameSuffix: " + rule.nameSuffix()) + ", role: " + roles(rule.roles(), rule.ignore()) + " }", FILE)).toList());
        tree.put("classes", configuration.classes().stream().map(single -> new Origin("{ class: "
            + single.className() + ", role: " + roles(single.roles(), single.ignore()) + " }", FILE)).toList());
        if (configuration.adapters() != null) {
            final var adapters = configuration.adapters();
            final Map<String, Object> section = new LinkedHashMap<>();
            put(section, "in.package", adapters.inPackage(), report, "adapters.in.package");
            put(section, "out.package", adapters.outPackage(), report, "adapters.out.package");
            put(section, "out.portPackage", adapters.portPackage(), report, "adapters.out.portPackage");
            tree.put("adapters", section);
        }
        final Map<String, Object> diagrams = new LinkedHashMap<>();
        diagrams.put("adapters", new Origin(String.valueOf(configuration.diagrams().adapters()),
            origin(report, "diagrams.adapters", "true")));
        diagrams.put("sequences", new Origin(String.valueOf(configuration.diagrams().sequences()),
            origin(report, "diagrams.sequences", "true")));
        tree.put("diagrams", diagrams);
        if (!configuration.partitions().entries().isEmpty()) {
            final List<Object> parts = new ArrayList<>();
            for (final PartitionsConfig.PartitionConfig part : configuration.partitions().entries()) {
                final Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("name", new Origin(part.name(), FILE));
                entry.put("packages", part.packages().stream().map(pattern -> new Origin(pattern,
                    origin(report, "partitions." + part.name() + ".packages", pattern))).toList());
                parts.add(entry);
            }
            tree.put("partitions", parts);
        }
        tree.put("redundant", report.redundant().stream().map(EffectiveConfigurationText::redundant).toList());
        return tree;
    }

    private static Map<String, Object> conventions(final DddlensConfiguration configuration,
            final ConventionReport report) {
        final Map<String, Object> conventions = new LinkedHashMap<>();
        for (final Convention convention : Convention.values()) {
            final boolean holds = configuration.conventions().holds(convention);
            final Optional<ConventionEffect> effect = report.effects().stream()
                .filter(each -> each.convention() == convention).findFirst();
            conventions.put(convention.id(), new Origin(holds ? "on" : "off", (holds ? "default" : FILE)
                + effect.map(each -> "; decided " + each.count()).orElse("")));
        }
        return conventions;
    }

    private static Map<String, Object> redundant(final RedundantEntry entry) {
        final Map<String, Object> map = new LinkedHashMap<>();
        map.put("section", entry.section());
        map.put("entry", entry.entry());
        map.put("coveredBy", entry.coveredBy());
        return map;
    }

    private static void put(final Map<String, Object> section, final String key, final String value,
            final ConventionReport report, final String reported) {
        if (value != null) {
            section.put(key, new Origin(value, origin(report, reported, value)));
        }
    }

    private static String origin(final ConventionReport report, final String section, final String value) {
        return report.added().stream().filter(entry -> entry.section().equals(section) && entry.entry().equals(value))
            .findFirst().map(ConventionEntry::convention).map(convention -> "convention:" + convention.id())
            .orElse(FILE);
    }

    private static String roles(final List<Role> roles, final boolean ignore) {
        if (ignore || roles.isEmpty()) {
            return "IGNORE";
        }
        return roles.size() == 1 ? roles.getFirst().name() : roles.stream().map(Role::name).toList().toString();
    }

    private static void yaml(final String key, final Object value, final String indent, final List<String> lines) {
        if (value instanceof Origin origin) {
            lines.add(indent + key + ": " + origin.value() + "   # " + origin.origin());
        } else if (value instanceof Map<?, ?> map) {
            lines.add(indent + key + ":" + (map.isEmpty() ? " {}" : ""));
            map.forEach((child, content) -> yaml(String.valueOf(child), content, indent + "  ", lines));
        } else if (value instanceof List<?> list) {
            lines.add(indent + key + ":" + (list.isEmpty() ? " []" : ""));
            for (final Object item : list) {
                if (item instanceof Origin origin) {
                    lines.add(indent + "  - " + origin.value() + "   # " + origin.origin());
                } else if (item instanceof Map<?, ?> map) {
                    boolean first = true;
                    for (final Map.Entry<?, ?> entry : map.entrySet()) {
                        final List<String> nested = new ArrayList<>();
                        yaml(String.valueOf(entry.getKey()), entry.getValue(), "", nested);
                        for (final String line : nested) {
                            lines.add(indent + (first ? "  - " : "    ") + line);
                            first = false;
                        }
                    }
                } else {
                    lines.add(indent + "  - " + item);
                }
            }
        } else {
            lines.add(indent + key + ": " + value);
        }
    }

    private static void json(final Object value, final StringBuilder out) {
        if (value instanceof Origin origin) {
            out.append("{\"value\":");
            string(origin.value(), out);
            out.append(",\"origin\":");
            string(origin.origin(), out);
            out.append('}');
        } else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            for (final Map.Entry<?, ?> entry : map.entrySet()) {
                out.append(first ? "" : ",");
                first = false;
                string(String.valueOf(entry.getKey()), out);
                out.append(':');
                json(entry.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof List<?> list) {
            out.append('[');
            for (int index = 0; index < list.size(); index++) {
                out.append(index == 0 ? "" : ",");
                json(list.get(index), out);
            }
            out.append(']');
        } else {
            string(String.valueOf(value), out);
        }
    }

    private static void string(final String text, final StringBuilder out) {
        out.append('"');
        for (final char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    /**
     * A value of the configuration with where it comes from.
     *
     * @param value  the value as written in the file
     * @param origin {@code file}, {@code convention:<id>} or {@code profile:<name>}, with notes
     */
    private record Origin(String value, String origin) {
    }
}
