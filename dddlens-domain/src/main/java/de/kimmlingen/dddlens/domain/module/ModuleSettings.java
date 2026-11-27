package de.kimmlingen.dddlens.domain.module;

import de.kimmlingen.dddlens.domain.finding.Severity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Settings of the modules.
 *
 * @param diagram        whether the module diagram is drawn
 * @param check          whether the direction of the dependencies is checked
 * @param severity       severity of the findings on the direction and of a framework in the domain
 * @param layers         layer per module, set instead of found from the roles
 * @param libraryGroups  further prefixes of libraries and their group
 * @param domainAllowed  prefixes of libraries the domain module may use although their group is blocked
 */
public record ModuleSettings(boolean diagram, boolean check, Severity severity, Map<String, ModuleLayer> layers,
        Map<String, LibraryGroup> libraryGroups, List<String> domainAllowed) {

    /**
     * Applies the defaults and copies the collections.
     *
     * @param diagram       diagram on or off
     * @param check         check on or off
     * @param severity      severity; {@code null} becomes {@link Severity#WARNING}
     * @param layers        layers or {@code null}
     * @param libraryGroups prefixes or {@code null}
     * @param domainAllowed allowed prefixes or {@code null}
     */
    public ModuleSettings {
        severity = severity == null ? Severity.WARNING : severity;
        layers = layers == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(layers));
        libraryGroups = libraryGroups == null ? Map.of()
            : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(libraryGroups));
        domainAllowed = domainAllowed == null ? List.of() : List.copyOf(domainAllowed);
    }

    /**
     * Returns the defaults: diagram and check on, findings as warnings.
     *
     * @return the settings
     */
    public static ModuleSettings defaults() {
        return new ModuleSettings(true, true, null, null, null, null);
    }
}
