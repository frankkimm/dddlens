package de.kimmlingen.dddlens.domain.deployment;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How environments are named: by default after the namespace; with a pattern of named groups, after the groups in
 * their order joined with {@code -}, applied to the namespace or to the name of the definition.
 *
 * @param pattern regular expression with named groups; {@code null} for the namespace itself
 * @param from    what the pattern is applied to
 */
public record EnvironmentNaming(Pattern pattern, Basis from) {

    /** The default: the namespace is the name. */
    public static final EnvironmentNaming DEFAULT = new EnvironmentNaming(null, Basis.NAMESPACE);

    private static final Pattern GROUP = Pattern.compile("\\(\\?<([a-zA-Z][a-zA-Z0-9]*)>");

    /**
     * Validates.
     *
     * @param pattern pattern or {@code null}
     * @param from    {@code null} becomes {@link Basis#NAMESPACE}
     */
    public EnvironmentNaming {
        from = from == null ? Basis.NAMESPACE : from;
    }

    /**
     * Names the environment of a delivery.
     *
     * @param namespace  target namespace; {@code null} or blank if none
     * @param definition name of the definition
     * @param cluster    target cluster; {@code null} if none
     * @return the environment
     */
    public Environment environment(final String namespace, final String definition, final String cluster) {
        final String ns = namespace == null || namespace.isBlank() ? "default" : namespace;
        final String subject = from == Basis.NAMESPACE ? ns : Objects.requireNonNull(definition, "definition");
        if (pattern != null) {
            final Matcher matcher = pattern.matcher(subject);
            if (matcher.matches()) {
                final List<String> parts = new ArrayList<>();
                final Matcher groups = GROUP.matcher(pattern.pattern());
                while (groups.find()) {
                    final String value = matcher.group(groups.group(1));
                    if (value != null && !value.isBlank()) {
                        parts.add(value);
                    }
                }
                if (!parts.isEmpty()) {
                    return new Environment(String.join("-", parts), parts, ns, cluster);
                }
            }
        }
        return new Environment(ns, List.of(ns), ns, cluster);
    }

    /** What the pattern is applied to. */
    public enum Basis {

        /** The target namespace. */
        NAMESPACE,

        /** The name of the definition. */
        DEFINITION
    }
}
