package de.kimmlingen.dddlens.domain.process;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Matches the name or pattern of a deployed resource against the path of a model: names with or without folders and
 * ending, patterns with {@code *} and {@code **} and the prefixes of a class path.
 */
final class ResourcePattern {

    private ResourcePattern() {
    }

    /**
     * Tells whether a resource names a model.
     *
     * @param resource name or pattern, e.g. {@code order}, {@code processes/order.bpmn} or
     *                 {@code classpath*:/bpmn/**}{@code /*.bpmn}
     * @param path     path of the model, with {@code /}
     * @return {@code true} if the resource names the model
     */
    static boolean matches(final String resource, final String path) {
        if (resource == null || resource.isBlank() || path == null) {
            return false;
        }
        String name = resource.strip().replace('\\', '/');
        final int colon = name.indexOf(':');
        if (colon > 0 && name.substring(0, colon).toLowerCase(Locale.ROOT).startsWith("classpath")) {
            name = name.substring(colon + 1);
        } else if (name.startsWith("file:")) {
            name = name.substring("file:".length());
        }
        while (name.startsWith("/")) {
            name = name.substring(1);
        }
        final String target = path.startsWith("/") ? path.substring(1) : path;
        if (name.contains("*") || name.contains("?")) {
            final Pattern glob = Pattern.compile("(?:.*/)?" + glob(name));
            return glob.matcher(target).matches();
        }
        if (target.equals(name) || target.endsWith("/" + name)) {
            return true;
        }
        // a name without ending, e.g. from a list in the configuration
        return withoutEnding(fileName(target)).equals(withoutEnding(fileName(name)))
            && (name.indexOf('/') < 0 || withoutEnding(target).endsWith(withoutEnding(name)));
    }

    private static String glob(final String pattern) {
        final StringBuilder regex = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            final char c = pattern.charAt(i);
            if (c == '*' && i + 1 < pattern.length() && pattern.charAt(i + 1) == '*') {
                i++;
                if (i + 1 < pattern.length() && pattern.charAt(i + 1) == '/') {
                    i++;
                    regex.append("(?:.*/)?");
                } else {
                    regex.append(".*");
                }
            } else if (c == '*') {
                regex.append("[^/]*");
            } else if (c == '?') {
                regex.append("[^/]");
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return regex.toString();
    }

    private static String fileName(final String path) {
        final int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static String withoutEnding(final String name) {
        final String lower = name.toLowerCase(Locale.ROOT);
        for (final String ending : new String[] {".bpmn20.xml", ".bpmn"}) {
            if (lower.endsWith(ending)) {
                return name.substring(0, name.length() - ending.length());
            }
        }
        return name;
    }
}
