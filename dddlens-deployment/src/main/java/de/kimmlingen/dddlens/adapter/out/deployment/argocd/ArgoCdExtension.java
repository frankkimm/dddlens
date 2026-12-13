package de.kimmlingen.dddlens.adapter.out.deployment.argocd;

import de.kimmlingen.dddlens.adapter.out.deployment.Icons;
import de.kimmlingen.dddlens.adapter.out.deployment.YamlDocuments;
import de.kimmlingen.dddlens.domain.deployment.DeliveryDefinition;
import de.kimmlingen.dddlens.domain.deployment.ResourceIcon;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.deployment.DefinitionFact;
import de.kimmlingen.dddlens.spi.deployment.DeploymentExtension;
import de.kimmlingen.dddlens.spi.deployment.DeploymentFiles;
import de.kimmlingen.dddlens.spi.deployment.IconFact;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the definitions of deliveries of Argo CD from YAML files: an {@code Application} with one or more sources
 * (files of values in their order, also from another source named with {@code $<ref>}), an {@code ApplicationSet}
 * with a list generator, which defines one application per element, and an application whose source is a folder of
 * further definitions ({@code directory}), which dddlens follows.
 */
public final class ArgoCdExtension implements DeploymentExtension {

    private static final String GROUP = "argoproj.io/";

    /** Placeholder of a template: {@code {{name}}} or, with Go templates, {@code {{ .name }}}. */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*\\.?([A-Za-z0-9_.\\-]+)\\s*}}");

    /** {@inheritDoc}. */
    @Override
    public Extension describe() {
        return Extension.builtIn("argocd", ExtensionKind.DEPLOYMENT);
    }

    /** {@inheritDoc}. */
    @Override
    public List<IconFact> icons() {
        return Icons.of(ResourceIcon.SOURCE_KINDS);
    }

    /** {@inheritDoc}. */
    @Override
    public List<DefinitionFact> definitions(final DeploymentFiles files) {
        final List<DefinitionFact> result = new ArrayList<>();
        for (final DeploymentFiles.File file : files.files()) {
            for (final YamlDocuments.Document document : YamlDocuments.read(file.text())) {
                final String apiVersion = YamlDocuments.text(document.content(), "apiVersion");
                if (apiVersion == null || !apiVersion.startsWith(GROUP)) {
                    continue;
                }
                final String kind = YamlDocuments.text(document.content(), "kind");
                if ("Application".equals(kind)) {
                    application(YamlDocuments.text(document.content(), "metadata", "name"),
                        YamlDocuments.at(document.content(), "spec"), DeliveryDefinition.Kind.SINGLE, file.path(),
                        document.line()).ifPresent(result::add);
                } else if ("ApplicationSet".equals(kind)) {
                    result.addAll(applicationSet(document, file.path()));
                }
            }
        }
        return result;
    }

    private static List<DefinitionFact> applicationSet(final YamlDocuments.Document document, final String file) {
        final Object template = YamlDocuments.at(document.content(), "spec", "template");
        final List<DefinitionFact> result = new ArrayList<>();
        for (final Object generator : YamlDocuments.list(document.content(), "spec", "generators")) {
            for (final Object element : YamlDocuments.list(generator, "list", "elements")) {
                if (!(element instanceof Map<?, ?> values)) {
                    continue;
                }
                final Map<String, String> flat = new LinkedHashMap<>();
                flatten("", values, flat);
                final Object filled = fill(template, flat);
                application(YamlDocuments.text(filled, "metadata", "name"), YamlDocuments.at(filled, "spec"),
                    DeliveryDefinition.Kind.GENERATED, file, document.line()).ifPresent(result::add);
            }
        }
        return result;
    }

    private static Optional<DefinitionFact> application(final String name, final Object spec,
            final DeliveryDefinition.Kind kind, final String file, final int line) {
        if (name == null || name.isBlank() || !(spec instanceof Map<?, ?>)) {
            return Optional.empty();
        }
        final List<Object> written = new ArrayList<>(YamlDocuments.list(spec, "sources"));
        if (YamlDocuments.at(spec, "source") instanceof Map<?, ?> single) {
            written.addFirst(single);
        }
        final Map<String, Object> named = new LinkedHashMap<>();
        written.forEach(source -> {
            final String reference = YamlDocuments.text(source, "ref");
            if (reference != null) {
                named.put(reference, source);
            }
        });
        final List<DeliveryDefinition.Source> sources = new ArrayList<>();
        boolean folder = false;
        String releaseName = null;
        for (final Object source : written) {
            final String repository = YamlDocuments.text(source, "repoURL");
            if (repository == null || repository.isBlank()) {
                continue;
            }
            final String ref = YamlDocuments.text(source, "targetRevision");
            final String path = YamlDocuments.text(source, "path");
            final boolean directory = YamlDocuments.at(source, "directory") instanceof Map<?, ?>;
            folder |= directory;
            releaseName = releaseName != null ? releaseName : YamlDocuments.text(source, "helm", "releaseName");
            final List<DeliveryDefinition.ValuesReference> values = new ArrayList<>();
            if (path != null && !directory) {
                for (final Object entry : YamlDocuments.list(source, "helm", "valueFiles")) {
                    values(String.valueOf(entry), repository, ref, path, named).ifPresent(values::add);
                }
            }
            sources.add(new DeliveryDefinition.Source(repository, ref, path, values, directory && Boolean.parseBoolean(
                YamlDocuments.text(source, "directory", "recurse")), YamlDocuments.text(source, "ref")));
        }
        final Object destination = YamlDocuments.at(spec, "destination");
        final String cluster = Optional.ofNullable(YamlDocuments.text(destination, "name"))
            .orElse(YamlDocuments.text(destination, "server"));
        return Optional.of(new DefinitionFact(name, folder ? DeliveryDefinition.Kind.AGGREGATE : kind, sources,
            YamlDocuments.text(destination, "namespace"), cluster, releaseName, file, line));
    }

    /**
     * Resolves a file of values: {@code $<ref>/<path>} inside the source named {@code ref}, otherwise relative to the
     * chart.
     */
    private static Optional<DeliveryDefinition.ValuesReference> values(final String entry, final String repository,
            final String ref, final String chart, final Map<String, Object> named) {
        if (entry.startsWith("$")) {
            final int slash = entry.indexOf('/');
            final Object source = slash < 0 ? null : named.get(entry.substring(1, slash));
            if (source == null) {
                return Optional.empty();
            }
            return Optional.of(new DeliveryDefinition.ValuesReference(YamlDocuments.text(source, "repoURL"),
                YamlDocuments.text(source, "targetRevision"), entry.substring(slash + 1)));
        }
        return Optional.of(new DeliveryDefinition.ValuesReference(repository, ref, normalized(chart + "/" + entry)));
    }

    private static String normalized(final String path) {
        final List<String> parts = new ArrayList<>();
        for (final String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else {
                parts.add(part);
            }
        }
        return String.join("/", parts);
    }

    private static void flatten(final String prefix, final Map<?, ?> values, final Map<String, String> flat) {
        values.forEach((key, value) -> {
            final String name = prefix + key;
            if (value instanceof Map<?, ?> nested) {
                flatten(name + ".", nested, flat);
            } else if (value != null) {
                flat.put(name, String.valueOf(value));
            }
        });
    }

    /** Copies a tree of the template with the placeholders of an element filled in; unknown ones stay. */
    private static Object fill(final Object tree, final Map<String, String> values) {
        if (tree instanceof Map<?, ?> map) {
            final Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, value) -> result.put(String.valueOf(fill(String.valueOf(key), values)),
                fill(value, values)));
            return result;
        }
        if (tree instanceof List<?> list) {
            return list.stream().map(value -> fill(value, values)).toList();
        }
        if (tree instanceof String text) {
            final Matcher matcher = PLACEHOLDER.matcher(text);
            final StringBuilder result = new StringBuilder();
            while (matcher.find()) {
                matcher.appendReplacement(result, Matcher.quoteReplacement(values.getOrDefault(matcher.group(1),
                    matcher.group())));
            }
            return matcher.appendTail(result).toString();
        }
        return tree;
    }
}
