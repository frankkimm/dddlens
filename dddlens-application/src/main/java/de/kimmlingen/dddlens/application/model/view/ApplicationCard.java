package de.kimmlingen.dddlens.application.model.view;

import java.time.Instant;
import java.util.Objects;

/**
 * An application as the views show it everywhere: name, version, documented state, outcome of the last run and key
 * figures.
 *
 * @param ref            the application
 * @param version        version; {@code null} if unknown
 * @param revision       commit the documentation was made from; {@code null} if unknown
 * @param lastRun        time of the last successful run (of its model export); {@code null} without one
 * @param state          outcome of the last run
 * @param failureStage   step that failed; {@code null} unless the last run failed
 * @param failureMessage cause; {@code null} unless the last run failed
 * @param metrics        key figures; {@code null} without model export
 * @param quick          {@code true} if the views show a quick run after a correction and the full run is still due
 * @param pending        {@code true} if the configuration differs from the last commit of its repository
 */
public record ApplicationCard(ElementRef ref, String version, String revision, Instant lastRun, State state,
        String failureStage, String failureMessage, Metrics metrics, boolean quick, boolean pending) {

    /**
     * Validates the components.
     *
     * @param ref            not {@code null}
     * @param version        version or {@code null}
     * @param revision       revision or {@code null}
     * @param lastRun        time or {@code null}
     * @param state          not {@code null}
     * @param failureStage   stage or {@code null}
     * @param failureMessage message or {@code null}
     * @param metrics        figures or {@code null}
     * @param quick          any
     * @param pending        any
     */
    public ApplicationCard {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(state, "state");
    }

    /**
     * Creates a card for the outputs of a full run.
     *
     * @param ref            not {@code null}
     * @param version        version or {@code null}
     * @param revision       revision or {@code null}
     * @param lastRun        time or {@code null}
     * @param state          not {@code null}
     * @param failureStage   stage or {@code null}
     * @param failureMessage message or {@code null}
     * @param metrics        figures or {@code null}
     */
    public ApplicationCard(final ElementRef ref, final String version, final String revision, final Instant lastRun,
            final State state, final String failureStage, final String failureMessage, final Metrics metrics) {
        this(ref, version, revision, lastRun, state, failureStage, failureMessage, metrics, false, false);
    }

    /**
     * Tells whether the views of the application can be shown.
     *
     * @return {@code true} if there is a model export
     */
    public boolean hasModel() {
        return metrics != null;
    }

    /** Outcome of the last run of an application. */
    public enum State {
        /** The last run succeeded. */
        OK,
        /** The last run failed; the views show the last successful one if there is any. */
        RUN_FAILED,
        /** The application has never been run. */
        NEVER_RUN,
        /** A run succeeded but wrote no model export. */
        EXPORT_MISSING
    }

    /**
     * Key figures of an application.
     *
     * @param types       types in scope
     * @param withoutRole types in scope without a role
     * @param findings    findings
     * @param errors      findings of level error
     * @param warnings    findings of level warning
     * @param useCases    use cases
     */
    public record Metrics(int types, int withoutRole, int findings, int errors, int warnings, int useCases) {
    }

    /**
     * A finding as the views show it.
     *
     * @param code     error code, e.g. {@code DDDLENS-103}
     * @param severity {@code ERROR}, {@code WARNING} or {@code INFO}
     * @param message  message in the language of the export
     * @param type     affected type; {@code null} if none
     */
    public record Finding(String code, String severity, String message, ElementRef type) {
    }

    /**
     * A file of the last full run that shows the same as a view: an image in its two forms, or a page.
     *
     * @param label    text to show
     * @param path     path below the folder of the workspace, with slashes: the page, or the image from nomnoml;
     *                 {@code null} for an image that exists from PlantUML only
     * @param plantUml the image from PlantUML, below the folder of the workspace; {@code null} for a page or an
     *                 image without it
     */
    public record FileLink(String label, String path, String plantUml) {

        /**
         * Creates the link to a page or to an image in one form only.
         *
         * @param label text to show
         * @param path  path below the folder of the workspace
         */
        public FileLink(final String label, final String path) {
            this(label, path, null);
        }
    }
}
