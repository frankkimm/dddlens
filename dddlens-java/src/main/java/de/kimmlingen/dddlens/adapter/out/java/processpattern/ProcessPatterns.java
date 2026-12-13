package de.kimmlingen.dddlens.adapter.out.java.processpattern;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig.DeploymentPattern;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig.WorkerPattern;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Applies the patterns of the section {@code processes} of {@code dddlens.yaml} to the code and the configuration of
 * an application: performers whose work type a configuration key names, either per implementation of a type with
 * the key from one of its methods, or for every matching key on behalf of the class that registers them; and models
 * deployed by names in the configuration. Projects describe their own way of registering this way without code.
 */
public final class ProcessPatterns {

    private ProcessPatterns() {
    }

    /**
     * The types the patterns name as registering workers; their own registrations need no further report.
     *
     * @param config the section {@code processes}
     * @return the types named by {@code registeredBy}
     */
    public static Set<TypeRef> registrars(final ProcessesConfig config) {
        if (!config.enabled()) {
            return Set.of();
        }
        return config.workers().stream().map(ProcessesConfig.WorkerPattern::registeredBy)
            .filter(name -> name != null && !name.isBlank()).map(TypeRef::of).collect(Collectors.toSet());
    }

    /**
     * Applies the patterns.
     *
     * @param config   the section {@code processes}
     * @param code     the code of the application
     * @param settings the values of its configuration files by key
     * @return the performers and deployments found, with the patterns that matched nothing
     */
    public static ProcessCode read(final ProcessesConfig config, final JavaCode code,
            final Map<String, ConfigurationValue> settings) {
        final List<Performer> performers = new ArrayList<>();
        final List<OpenPerformer> open = new ArrayList<>();
        final List<ProcessDeployment> deployments = new ArrayList<>();
        final List<String> unused = new ArrayList<>();
        for (final WorkerPattern pattern : config.workers()) {
            final int before = performers.size() + open.size();
            if (pattern.implementing().isEmpty()) {
                configurationOnly(pattern, settings, performers);
            } else {
                implementations(pattern, code, settings, performers, open);
            }
            if (performers.size() + open.size() == before) {
                unused.add("workers: " + pattern.label());
            }
        }
        for (final DeploymentPattern pattern : config.deployments()) {
            final List<String> values = new ArrayList<>();
            matching(pattern.configuration(), settings).forEach(value -> values.addAll(value.fixedValues()));
            if (values.isEmpty()) {
                unused.add("deployments: " + pattern.configuration());
            } else {
                deployments.add(new ProcessDeployment(null, pattern.processId() ? List.of() : values,
                    pattern.processId() ? values : List.of(), TypeSource.PATTERN));
            }
        }
        return new ProcessCode(performers, deployments, List.of(), open, unused);
    }

    private static void configurationOnly(final WorkerPattern pattern, final Map<String, ConfigurationValue> settings,
            final List<Performer> performers) {
        final TypeRef registeredBy = TypeRef.of(pattern.registeredBy());
        for (final ConfigurationValue value : matching(pattern.workType(), settings)) {
            value.fixedValues().forEach(workType -> performers.add(new Performer(registeredBy, pattern.method(),
                new NamedValue(workType, TypeSource.PATTERN), kind(pattern))));
        }
    }

    private static void implementations(final WorkerPattern pattern, final JavaCode code,
            final Map<String, ConfigurationValue> settings, final List<Performer> performers,
            final List<OpenPerformer> open) {
        for (final JavaType type : code.types()) {
            if (type.isInterface() || type.isAbstract() || !code.allSupertypes(type).contains(pattern.implementing())) {
                continue;
            }
            final TypeRef ref = TypeRef.of(type.name());
            final String key = code.returns(type).stream().filter(found -> found.method().equals(pattern.key()))
                .map(found -> found.value().nonBlankText()).filter(java.util.Objects::nonNull).findFirst()
                .orElse(null);
            if (key == null) {
                open.add(new OpenPerformer(ref, pattern.key(), "", 0, pattern.key() + "() returns no text"));
                continue;
            }
            final String name = pattern.workType().replace("{key}", key);
            final ConfigurationValue value = settings.get(name);
            final Set<String> workTypes = value == null ? Set.of() : value.fixedValues();
            if (workTypes.isEmpty()) {
                open.add(new OpenPerformer(ref, pattern.method(), "", 0, "the configuration has no value for "
                    + name));
            }
            workTypes.forEach(workType -> performers.add(new Performer(ref, pattern.method(), new NamedValue(
                workType, TypeSource.PATTERN), kind(pattern))));
        }
    }

    /** The values whose key matches a pattern in which {@code *} stands for exactly one segment. */
    private static List<ConfigurationValue> matching(final String pattern,
            final Map<String, ConfigurationValue> settings) {
        final StringBuilder regex = new StringBuilder();
        for (final String part : pattern.split("\\*", -1)) {
            if (!regex.isEmpty()) {
                regex.append("[^.]+");
            }
            regex.append(Pattern.quote(part));
        }
        final Pattern compiled = Pattern.compile(regex.toString());
        return settings.entrySet().stream().filter(entry -> compiled.matcher(entry.getKey()).matches())
            .map(Map.Entry::getValue).toList();
    }

    private static Performer.Kind kind(final WorkerPattern pattern) {
        return switch (pattern.kind()) {
            case STEP -> Performer.Kind.STEP;
            case COMPANION -> Performer.Kind.COMPANION;
            case JUMP -> Performer.Kind.JUMP;
        };
    }
}
