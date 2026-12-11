package de.kimmlingen.dddlens.domain.frontend;

import de.kimmlingen.dddlens.domain.api.ApiMatch;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A frontend of the workspace after reading and matching.
 *
 * @param name           name in the workspace
 * @param frontend       what was read; {@code null} if no reader knows the project
 * @param specifications the specifications per application that serves them
 * @param match          the calls and operations with their targets and the findings; {@code null} without frontend
 * @param problems       what could not be read, e.g. a specification
 */
public record AnalysedFrontend(String name, FrontendApplication frontend,
        Map<String, List<ApiSpecification>> specifications, ApiMatch match, List<String> problems) {

    /**
     * Validates and copies.
     *
     * @param name           not {@code null}
     * @param frontend       may be {@code null}
     * @param specifications copied; {@code null} becomes empty
     * @param match          may be {@code null}
     * @param problems       copied; {@code null} becomes empty
     */
    public AnalysedFrontend {
        Objects.requireNonNull(name, "name");
        specifications = specifications == null ? Map.of()
            : Collections.unmodifiableMap(new LinkedHashMap<>(specifications));
        problems = problems == null ? List.of() : List.copyOf(problems);
    }

    /**
     * Tells whether the frontend was read.
     *
     * @return {@code true} with a frontend
     */
    public boolean read() {
        return frontend != null;
    }
}
