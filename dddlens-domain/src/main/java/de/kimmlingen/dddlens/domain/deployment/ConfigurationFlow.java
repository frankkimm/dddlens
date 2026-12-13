package de.kimmlingen.dddlens.domain.deployment;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.source.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemFinding;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Follows the values of the configuration properties of an application per environment: from the files of values
 * over the environment variables of its workloads, which hold a fixed value or read a key of a configuration or a
 * secret, to the property, which the variable sets directly by its name or through a placeholder {@code ${NAME}} in
 * the configuration files, and so to the channels named by the property.
 * <ul>
 * <li>A variable named after the property wins over the configuration files, as configuration libraries look up the
 * environment first. Which names a key has as variable is the knowledge of the language.</li>
 * <li>The profile of the configuration files in an environment is that of a fixed variable {@code QUARKUS_PROFILE} or
 * {@code SPRING_PROFILES_ACTIVE}, else {@code prod}, the profile Quarkus runs with; the values without profile apply
 * where a profile names none.</li>
 * <li>Values of secrets are never read: a property from a secret shows only the secret and its key.</li>
 * <li>A property that gets no value in an environment the application is delivered to takes the default the code
 * names; without one it is the finding {@link SystemFinding.Category#PROPERTY_WITHOUT_VALUE}.</li>
 * </ul>
 */
public final class ConfigurationFlow {

    /** Variables that choose the profile of the configuration files. */
    public static final List<String> PROFILE_VARIABLES = List.of("QUARKUS_PROFILE", "SPRING_PROFILES_ACTIVE");

    /** Profile that applies when no variable chooses one. */
    public static final String RUNTIME_PROFILE = "prod";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}:]+)(?::([^}]*))?}");

    private final Function<String, List<String>> environmentNames;

    /**
     * Creates the flow.
     *
     * @param environmentNames the names of the environment variables that set a key, in the order they are looked
     *                         up
     */
    public ConfigurationFlow(final Function<String, List<String>> environmentNames) {
        this.environmentNames = Objects.requireNonNull(environmentNames, "environmentNames");
    }

    /**
     * Follows the values of the properties of an application.
     *
     * @param application the application
     * @param properties  the properties it reads, each with the channels it names
     * @param deliveries  all deliveries; only the rendered ones of the application count
     * @param values      the lines of a file of values; empty if it cannot be read
     * @return the values per property and environment with the findings
     */
    public Result flow(final String application, final List<Property> properties, final List<Delivery> deliveries,
            final Function<Delivery.ValuesSource, List<String>> values) {
        final Map<String, List<Delivery>> byEnvironment = new LinkedHashMap<>();
        deliveries.stream().filter(delivery -> delivery.delivers(application)
            && delivery.rendering() == Delivery.Rendering.RENDERED).forEach(delivery -> byEnvironment
                .computeIfAbsent(delivery.environment(), key -> new ArrayList<>()).add(delivery));
        final List<Scope> scopes = byEnvironment.entrySet().stream().map(entry -> new Scope(entry.getKey(),
            application, entry.getValue(), values)).toList();
        final List<PropertyValues> result = new ArrayList<>();
        final List<SystemFinding> findings = new ArrayList<>();
        for (final Property property : properties) {
            final List<PropertyValues.EnvironmentValue> perEnvironment = new ArrayList<>();
            for (final Scope scope : scopes) {
                final PropertyValues.EnvironmentValue resolved = resolve(property.setting(), scope);
                final PropertyValues.EnvironmentValue value = resolved.source() == PropertyValues.Source.NONE
                    && property.codeDefault() != null ? scope.codeDefault(property.codeDefault()) : resolved;
                perEnvironment.add(value);
                if (value.source() == PropertyValues.Source.NONE) {
                    findings.add(SystemFinding.of(SystemFinding.Category.PROPERTY_WITHOUT_VALUE, application,
                        scope.environment + " " + application + " " + property.setting().key(), "The property "
                            + property.setting().key() + " of " + application + " gets no value in "
                            + scope.environment + " (profile " + scope.profile + ")"));
                }
            }
            result.add(new PropertyValues(application, property.setting().key(), perEnvironment,
                property.channels(), property.readers()));
        }
        return new Result(result, findings);
    }

    /** The value with the place where the configuration files write it for the profile of the environment. */
    private PropertyValues.EnvironmentValue resolve(final ConfigurationValue setting, final Scope scope) {
        final PropertyValues.EnvironmentValue value = follow(setting, scope);
        final String place = setting.values().containsKey(scope.profile) ? setting.places().get(scope.profile)
            : setting.places().get(ConfigurationValue.DEFAULT_PROFILE);
        return new PropertyValues.EnvironmentValue(value.environment(), value.profile(), value.value(),
            value.source(), value.variable(), value.holder(), value.origins(), place, value.entries());
    }

    private PropertyValues.EnvironmentValue follow(final ConfigurationValue setting, final Scope scope) {
        for (final String name : environmentNames.apply(setting.key())) {
            final Optional<PropertyValues.EnvironmentValue> direct = scope.variable(name);
            if (direct.isPresent()) {
                return direct.get();
            }
        }
        final String written = setting.values().getOrDefault(scope.profile,
            setting.values().get(ConfigurationValue.DEFAULT_PROFILE));
        if (written == null) {
            return scope.none();
        }
        final Matcher whole = PLACEHOLDER.matcher(written);
        if (whole.matches()) {
            final Optional<PropertyValues.EnvironmentValue> through = scope.variable(whole.group(1));
            if (through.isPresent()) {
                return through.get();
            }
            final String fallback = whole.group(2);
            return fallback == null || fallback.isEmpty() ? scope.none() : scope.file(fallback);
        }
        // placeholders inside a longer value take fixed values of the environment; others stay as written
        final Matcher inner = PLACEHOLDER.matcher(written);
        final StringBuilder resolved = new StringBuilder();
        while (inner.find()) {
            final String replacement = scope.variable(inner.group(1)).map(PropertyValues.EnvironmentValue::value)
                .orElse(inner.group(2) == null ? inner.group() : inner.group(2));
            inner.appendReplacement(resolved, Matcher.quoteReplacement(replacement == null ? inner.group()
                : replacement));
        }
        inner.appendTail(resolved);
        return scope.file(resolved.toString());
    }

    /**
     * A property an application reads.
     *
     * @param setting  the key with its values per profile from the configuration files
     * @param channels names of the channels it names
     * @param readers     the places in the code that read it, as {@code <class>#<member>}
     * @param codeDefault the default the code names; {@code null} if it names none, then the property needs a value
     */
    public record Property(ConfigurationValue setting, List<String> channels, List<String> readers,
            String codeDefault) {

        /**
         * Validates and copies.
         *
         * @param setting     not {@code null}
         * @param channels    {@code null} becomes empty
         * @param readers     {@code null} becomes empty
         * @param codeDefault default or {@code null}
         */
        public Property {
            Objects.requireNonNull(setting, "setting");
            channels = channels == null ? List.of() : List.copyOf(channels);
            readers = readers == null ? List.of() : List.copyOf(readers);
        }

        /**
         * Creates a property only channels name.
         *
         * @param setting  the key with its values
         * @param channels names of the channels
         */
        public Property(final ConfigurationValue setting, final List<String> channels) {
            this(setting, channels, null, null);
        }
    }

    /**
     * The values with their findings.
     *
     * @param values   per property the values per environment
     * @param findings the properties without value
     */
    public record Result(List<PropertyValues> values, List<SystemFinding> findings) {

        /**
         * Copies.
         *
         * @param values   {@code null} becomes empty
         * @param findings {@code null} becomes empty
         */
        public Result {
            values = values == null ? List.of() : List.copyOf(values);
            findings = findings == null ? List.of() : List.copyOf(findings);
        }
    }

    /** A resource with the delivery it belongs to. */
    private record Placed(Delivery delivery, Resource resource) {
    }

    /** What the workloads of an application set in one environment. */
    private static final class Scope {

        private static final Pattern ITEM = Pattern.compile("^\\s*(?:-\\s*)?name:\\s*[\"']?([^\"'\\s#]+)[\"']?\\s*$");

        private static final Pattern KEY = Pattern.compile("^\\s*[\"']?([^\"'\\s:#]+)[\"']?\\s*:.*$");

        private final String environment;
        private final String profile;
        private final List<Delivery> deliveries;
        private final Function<Delivery.ValuesSource, List<String>> values;
        private final Map<String, ResourceConcept.EnvironmentEntry> variables = new LinkedHashMap<>();
        private final Map<String, Map<String, String>> configurations = new LinkedHashMap<>();
        private final Map<String, List<String>> secrets = new LinkedHashMap<>();
        private final List<String> fromAll = new ArrayList<>();
        /** The workload that names a variable and the resource of a configuration, by name, with its delivery. */
        private final Map<String, Placed> workloads = new LinkedHashMap<>();
        private final Map<String, Placed> holders = new LinkedHashMap<>();

        Scope(final String environment, final String application, final List<Delivery> deliveries,
                final Function<Delivery.ValuesSource, List<String>> values) {
            this.environment = environment;
            this.deliveries = deliveries;
            this.values = values;
            for (final Delivery delivery : deliveries) {
                for (final Resource resource : delivery.resources()) {
                    if (resource.application() != null && !resource.application().equals(application)) {
                        continue;
                    }
                    switch (resource.concept()) {
                        case ResourceConcept.Workload workload when !workload.job() -> {
                            workload.environment().forEach(entry -> {
                                variables.putIfAbsent(entry.name(), entry);
                                workloads.putIfAbsent(entry.name(), new Placed(delivery, resource));
                            });
                            fromAll.addAll(workload.mountedConfigs());
                        }
                        case ResourceConcept.ConfigSource config -> {
                            configurations.put(resource.name(), config.keys());
                            holders.put("ConfigMap/" + resource.name(), new Placed(delivery, resource));
                        }
                        case ResourceConcept.SecretRef secret -> {
                            secrets.put(resource.name(), secret.keys());
                            holders.put("Secret/" + resource.name(), new Placed(delivery, resource));
                        }
                        case null, default -> {
                            // other resources hold no values of the configuration
                        }
                    }
                }
            }
            this.profile = PROFILE_VARIABLES.stream().map(variables::get).filter(Objects::nonNull)
                .map(ResourceConcept.EnvironmentEntry::value).filter(value -> value != null && !value.isBlank())
                .map(value -> value.split(",")[0].strip()).findFirst().orElse(RUNTIME_PROFILE);
        }

        /** The value of a variable of the workloads, from its entry or from all keys of a configuration. */
        Optional<PropertyValues.EnvironmentValue> variable(final String name) {
            final ResourceConcept.EnvironmentEntry entry = variables.get(name);
            if (entry != null) {
                if (entry.secretRef() != null) {
                    return Optional.of(secret(name, entry.secretRef().name(), entry.secretRef().key()));
                }
                if (entry.configRef() != null) {
                    return Optional.of(configuration(name, entry.configRef().name(), entry.configRef().key()));
                }
                return Optional.of(new PropertyValues.EnvironmentValue(environment, profile, entry.value(),
                    PropertyValues.Source.VARIABLE, name, "", origins(name), null, entries(name, null, null)));
            }
            for (final String mounted : fromAll) {
                final String holder = mounted.substring(mounted.indexOf('/') + 1);
                if (mounted.startsWith("ConfigMap/") && configurations.getOrDefault(holder, Map.of())
                    .containsKey(name)) {
                    return Optional.of(configuration(name, holder, name));
                }
                if (mounted.startsWith("Secret/") && secrets.getOrDefault(holder, List.of()).contains(name)) {
                    return Optional.of(secret(name, holder, name));
                }
            }
            return Optional.empty();
        }

        PropertyValues.EnvironmentValue none() {
            return new PropertyValues.EnvironmentValue(environment, profile, null, PropertyValues.Source.NONE, "",
                "", List.of());
        }

        PropertyValues.EnvironmentValue codeDefault(final String value) {
            return new PropertyValues.EnvironmentValue(environment, profile, value, PropertyValues.Source.DEFAULT, "",
                "", List.of());
        }

        PropertyValues.EnvironmentValue file(final String value) {
            return new PropertyValues.EnvironmentValue(environment, profile, value, PropertyValues.Source.FILE, "",
                "", List.of());
        }

        private PropertyValues.EnvironmentValue configuration(final String name, final String holder,
                final String key) {
            final Map<String, String> keys = configurations.getOrDefault(holder, Map.of());
            final List<SourceLocation> origins = new ArrayList<>(origins(name));
            if (key != null && !key.equals(name)) {
                origins.addAll(origins(key));
            }
            return new PropertyValues.EnvironmentValue(environment, profile, key == null ? null : keys.get(key),
                PropertyValues.Source.CONFIGURATION, name, "ConfigMap/" + holder + (key == null ? "" : " " + key),
                origins, null, entries(name, "ConfigMap/" + holder, key));
        }

        private PropertyValues.EnvironmentValue secret(final String name, final String holder, final String key) {
            return new PropertyValues.EnvironmentValue(environment, profile, null, PropertyValues.Source.SECRET,
                name, "Secret/" + holder + (key == null ? "" : " " + key), List.of(), null,
                entries(name, "Secret/" + holder, key));
        }

        /**
         * The entries of the templates a value passes: the variable in the template of its workload and the key in
         * the template of its configuration or secret.
         */
        private List<SourceLocation> entries(final String variable, final String holder, final String key) {
            final List<SourceLocation> result = new ArrayList<>();
            final Placed workload = workloads.get(variable);
            if (workload != null) {
                entry(workload, ITEM, variable).ifPresent(result::add);
            }
            final Placed held = holder == null ? null : holders.get(holder);
            if (held != null) {
                entry(held, KEY, key == null ? variable : key).ifPresent(result::add);
            }
            return result;
        }

        /**
         * The line of the template of a resource that names an entry, searched from the line of the resource to the
         * end of its document; the line of the resource when no line names it literally, e.g. in a loop.
         */
        private Optional<SourceLocation> entry(final Placed placed, final Pattern pattern, final String name) {
            final Resource resource = placed.resource();
            if (resource.template() == null || resource.line() <= 0) {
                return Optional.empty();
            }
            final Delivery.ChartSource chart = placed.delivery().chart();
            final String path = chart.file(resource.template());
            final List<String> lines = values.apply(new Delivery.ValuesSource(chart.repository(), chart.ref(),
                chart.commit(), path, true));
            int line = resource.line();
            for (int index = resource.line(); index < lines.size(); index++) {
                if (lines.get(index).startsWith("---")) {
                    break;
                }
                final Matcher matcher = pattern.matcher(lines.get(index));
                if (matcher.matches() && matcher.group(1).equals(name)) {
                    line = index + 1;
                    break;
                }
            }
            return Optional.of(new SourceLocation(chart.repository(), chart.ref(), chart.commit(), path, line));
        }

        /**
         * The lines of the files of values that name a variable or a key, as an entry {@code name: <name>} or as a
         * key {@code <name>:}, in the order the files are applied.
         */
        private List<SourceLocation> origins(final String name) {
            final List<SourceLocation> result = new ArrayList<>();
            for (final Delivery delivery : deliveries) {
                for (final Delivery.ValuesSource source : delivery.values()) {
                    if (!source.exists()) {
                        continue;
                    }
                    final List<String> lines = values.apply(source);
                    for (int index = 0; index < lines.size(); index++) {
                        final Matcher item = ITEM.matcher(lines.get(index));
                        final Matcher key = KEY.matcher(lines.get(index));
                        if (item.matches() && item.group(1).equals(name)
                            || !item.matches() && key.matches() && key.group(1).equals(name)) {
                            result.add(new SourceLocation(source.repository(), source.ref(), source.commit(),
                                source.path(), index + 1));
                        }
                    }
                }
            }
            return result;
        }
    }
}
