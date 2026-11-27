package de.kimmlingen.dddlens.domain.model;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Package pattern with ArchUnit semantics: {@code ..} stands for any number of package segments.
 *
 * <ul>
 * <li>{@code com.example.domain} matches exactly that package,</li>
 * <li>{@code com.example.domain..} matches the package and all subpackages,</li>
 * <li>{@code ..mapper..} matches every package that contains a segment {@code mapper},</li>
 * <li>{@code com.example..dto..} matches every package below {@code com.example} with a segment {@code dto}.</li>
 * </ul>
 *
 * @param expression the absolute pattern (relative patterns are resolved by {@link #relativeTo(String, String)})
 */
public record PackagePattern(String expression) {

    private static final String SEGMENT = "[^.]+";

    /** Compiled patterns per expression; their number is bounded by the patterns of the configuration. */
    private static final Map<String, Pattern> COMPILED = new ConcurrentHashMap<>();

    /**
     * Validates the expression.
     *
     * @param expression the pattern; must not be blank
     */
    public PackagePattern {
        Objects.requireNonNull(expression, "expression");
        if (expression.isBlank()) {
            throw new IllegalArgumentException("package pattern must not be blank");
        }
    }

    /**
     * Resolves a pattern relative to a base package. Patterns starting with {@code ..} are kept as they are.
     *
     * @param basePackage base package, may be empty
     * @param pattern     relative or absolute pattern
     * @return the absolute pattern
     */
    public static PackagePattern relativeTo(final String basePackage, final String pattern) {
        if (pattern.startsWith("..") || basePackage == null || basePackage.isEmpty()
            || pattern.equals(basePackage) || pattern.startsWith(basePackage + ".")) {
            return new PackagePattern(pattern);
        }
        return new PackagePattern(basePackage + "." + pattern);
    }

    /**
     * Tells whether the package matches.
     *
     * @param packageName package name
     * @return {@code true} if it matches
     */
    public boolean matches(final String packageName) {
        // compiled once per expression: the analysis matches every type against every pattern
        return COMPILED.computeIfAbsent(expression, PackagePattern::toRegex).matcher(packageName).matches();
    }

    private static Pattern toRegex(final String expression) {
        final StringBuilder regex = new StringBuilder();
        String rest = expression;
        if (rest.startsWith("..")) {
            regex.append("(?:").append(SEGMENT).append("\\.)*");
            rest = rest.substring(2);
        }
        final boolean openEnd = rest.endsWith("..");
        if (openEnd) {
            rest = rest.substring(0, rest.length() - 2);
        }
        final String[] parts = rest.split("\\.\\.", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append("(?:\\.").append(SEGMENT).append(")*\\.");
            }
            regex.append(Pattern.quote(parts[i]));
        }
        if (openEnd) {
            regex.append("(?:\\.").append(SEGMENT).append(")*");
        }
        return Pattern.compile(regex.toString());
    }

    @Override
    public String toString() {
        return expression;
    }
}
