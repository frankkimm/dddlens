package de.kimmlingen.dddlens.domain.workspace;

import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Result of a workspace run.
 *
 * @param workspaceFile the workspace file
 * @param applications  results in the order of the workspace
 * @param index         entry page of the workspace; {@code null} before it is written
 * @param system        result of the system overview; {@code null} if the run made none
 * @param frontends     the frontends read and matched, in the order of the workspace
 */
public record WorkspaceResult(Path workspaceFile, List<ApplicationResult> applications, Path index,
        SystemResult system, List<AnalysedFrontend> frontends) {

    /**
     * Validates the components and copies the results.
     *
     * @param workspaceFile the workspace file
     * @param applications  results
     * @param index         entry page or {@code null}
     * @param system        system result or {@code null}
     * @param frontends     copied; {@code null} becomes empty
     */
    public WorkspaceResult {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? List.of() : List.copyOf(applications);
        frontends = frontends == null ? List.of() : List.copyOf(frontends);
    }

    /**
     * Creates a result without frontends.
     *
     * @param workspaceFile the workspace file
     * @param applications  results
     * @param index         entry page or {@code null}
     * @param system        system result or {@code null}
     */
    public WorkspaceResult(final Path workspaceFile, final List<ApplicationResult> applications, final Path index,
            final SystemResult system) {
        this(workspaceFile, applications, index, system, List.of());
    }

    /**
     * Creates a result without system overview.
     *
     * @param workspaceFile the workspace file
     * @param applications  results
     * @param index         entry page or {@code null}
     */
    public WorkspaceResult(final Path workspaceFile, final List<ApplicationResult> applications, final Path index) {
        this(workspaceFile, applications, index, null);
    }

    /**
     * Whether no application and not the system overview failed.
     *
     * @return {@code true} if every application was documented without error findings and the overview, if made,
     *         did not fail
     */
    public boolean successful() {
        return applications.stream().noneMatch(ApplicationResult::failed) && (system == null || !system.failed());
    }

    /**
     * Number of failed applications.
     *
     * @return failed applications
     */
    public long failedCount() {
        return applications.stream().filter(ApplicationResult::failed).count();
    }

    /**
     * The same result with its entry page.
     *
     * @param page the written entry page
     * @return the result with the page
     */
    public WorkspaceResult withIndex(final Path page) {
        return new WorkspaceResult(workspaceFile, applications, page, system, frontends);
    }

    /**
     * The same result with the result of the system overview.
     *
     * @param overview the system result
     * @return the result with the system
     */
    public WorkspaceResult withSystem(final SystemResult overview) {
        return new WorkspaceResult(workspaceFile, applications, index, overview, frontends);
    }

    /**
     * Returns the result with the frontends.
     *
     * @param read the frontends read and matched
     * @return a copy with them
     */
    public WorkspaceResult withFrontends(final List<AnalysedFrontend> read) {
        return new WorkspaceResult(workspaceFile, applications, index, system, read);
    }
}
