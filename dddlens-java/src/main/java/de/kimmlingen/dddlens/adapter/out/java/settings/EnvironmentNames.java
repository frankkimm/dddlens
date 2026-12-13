package de.kimmlingen.dddlens.adapter.out.java.settings;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The names of the environment variables that set a configuration property of a Java application, in the order
 * MicroProfile Config (and so Quarkus) and then Spring look them up.
 * <ul>
 * <li>MicroProfile Config: the key itself, then every character that is not a letter or digit replaced by
 * {@code _}, then the same in capitals. A quoted segment, e.g. {@code quarkus.datasource."orders".jdbc.url}, so
 * becomes {@code QUARKUS_DATASOURCE__ORDERS__JDBC_URL}, an index {@code [0]} becomes {@code _0_}.</li>
 * <li>Spring relaxed binding: dots and brackets of an index become {@code _}, dashes vanish, all in capitals, e.g.
 * {@code spring.main.log-startup-info} becomes {@code SPRING_MAIN_LOGSTARTUPINFO}.</li>
 * </ul>
 */
public final class EnvironmentNames {

    private EnvironmentNames() {
    }

    /**
     * Returns the names of the variables for a key.
     *
     * @param key the key of the property; {@code null} or blank names none
     * @return the names without repetition, in the order of lookup
     */
    public static List<String> of(final String key) {
        if (key == null || key.isBlank()) {
            return List.of();
        }
        final String stripped = key.strip();
        final Set<String> names = new LinkedHashSet<>();
        names.add(stripped);
        final String replaced = stripped.replaceAll("[^A-Za-z0-9]", "_");
        names.add(replaced);
        names.add(replaced.toUpperCase(Locale.ROOT));
        names.add(stripped.replace("-", "").replaceAll("\\[(\\d+)]\\.?", "_$1_").replace('.', '_')
            .replaceAll("_+$", "").toUpperCase(Locale.ROOT));
        return List.copyOf(names);
    }
}
