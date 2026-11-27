package de.kimmlingen.dddlens.domain.usecase;

import java.util.List;
import java.util.Objects;

/**
 * The part of a use case view in another application of the workspace.
 *
 * @param application name of the other application
 * @param via         client type or channel the view continues through
 * @param certainty   how certain the continuation is
 * @param views       views of the use cases started there
 */
public record Continuation(String application, String via, Certainty certainty, List<UseCaseView> views) {

    /**
     * Validates the components and copies the views.
     *
     * @param application application; required
     * @param via         client or channel; required
     * @param certainty   certainty; required
     * @param views       views or {@code null} for none
     */
    public Continuation {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(via, "via");
        Objects.requireNonNull(certainty, "certainty");
        views = views == null ? List.of() : List.copyOf(views);
    }
}
