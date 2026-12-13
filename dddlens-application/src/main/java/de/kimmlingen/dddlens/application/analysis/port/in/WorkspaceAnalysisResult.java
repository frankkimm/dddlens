package de.kimmlingen.dddlens.application.analysis.port.in;

import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.ApplicationFailure;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Result of the analysis of a workspace.
 *
 * @param workspaceFile the workspace file
 * @param applications  the result of each application, in the order of the workspace file
 * @param frontends     the frontends found in the folders of the applications and of the workspace file that the
 *                      workspace does not name yet, each with the entry proposed for it
 * @param contracts     per application the AsyncAPI descriptions found in its project and dependencies that the
 *                      workspace does not list yet
 * @param deployments   the sources of deliveries found in the projects, for a workspace file that names none yet
 */
public record WorkspaceAnalysisResult(Path workspaceFile, List<ApplicationAnalysis> applications,
        List<FrontendProposal> frontends, List<ContractProposal> contracts,
        List<DeploymentSettings.Source> deployments) {

    /**
     * A result without found sources of deliveries.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     * @param frontends     {@code null} becomes empty
     * @param contracts     {@code null} becomes empty
     */
    public WorkspaceAnalysisResult(final Path workspaceFile, final List<ApplicationAnalysis> applications,
            final List<FrontendProposal> frontends, final List<ContractProposal> contracts) {
        this(workspaceFile, applications, frontends, contracts, List.of());
    }

    /**
     * A result without found descriptions.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     * @param frontends     {@code null} becomes empty
     */
    public WorkspaceAnalysisResult(final Path workspaceFile, final List<ApplicationAnalysis> applications,
            final List<FrontendProposal> frontends) {
        this(workspaceFile, applications, frontends, List.of());
    }

    /**
     * The descriptions proposed for the entry {@code apis} of an application.
     *
     * @param application the name of the application
     * @param apis        the descriptions: files relative to the workspace file, jars by coordinate
     */
    public record ContractProposal(String application, List<ApiSource> apis) {

        /**
         * Copies the descriptions.
         *
         * @param application not {@code null}
         * @param apis        {@code null} becomes empty
         */
        public ContractProposal {
            Objects.requireNonNull(application, "application");
            apis = apis == null ? List.of() : List.copyOf(apis);
        }
    }

    /**
     * Copies the lists.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     * @param frontends     {@code null} becomes empty
     * @param contracts     {@code null} becomes empty
     * @param deployments   {@code null} becomes empty
     */
    public WorkspaceAnalysisResult {
        Objects.requireNonNull(workspaceFile, "workspaceFile");
        applications = applications == null ? List.of() : List.copyOf(applications);
        frontends = frontends == null ? List.of() : List.copyOf(frontends);
        contracts = contracts == null ? List.of() : List.copyOf(contracts);
        deployments = deployments == null ? List.of() : List.copyOf(deployments);
    }

    /**
     * A result without found frontends.
     *
     * @param workspaceFile not {@code null}
     * @param applications  {@code null} becomes empty
     */
    public WorkspaceAnalysisResult(final Path workspaceFile, final List<ApplicationAnalysis> applications) {
        this(workspaceFile, applications, List.of());
    }

    /**
     * The entry of the workspace file proposed for a found frontend; only what differs from the conventions.
     *
     * @param name      the proposed name, the name of the folder
     * @param directory the folder of the frontend, relative to the folder of the workspace file
     * @param framework the recognised framework, e.g. {@code angular}
     * @param apis      the descriptions of interfaces its scripts generate clients from
     * @param prefixes  the prefixes of its proxy configuration, each with the application whose HTTP port its target
     *                  names; {@code null} as application if none or several do
     */
    public record FrontendProposal(String name, String directory, String framework, List<String> apis,
            List<PrefixProposal> prefixes) {

        /**
         * Validates and copies.
         *
         * @param name      not {@code null}
         * @param directory not {@code null}
         * @param framework not {@code null}
         * @param apis      {@code null} becomes empty
         * @param prefixes  {@code null} becomes empty
         */
        public FrontendProposal {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(directory, "directory");
            Objects.requireNonNull(framework, "framework");
            apis = apis == null ? List.of() : List.copyOf(apis);
            prefixes = prefixes == null ? List.of() : List.copyOf(prefixes);
        }
    }

    /**
     * A prefix of a found frontend.
     *
     * @param prefix      the start of the addresses
     * @param application the application that serves it; {@code null} if not known
     * @param rewrite     what the prefix becomes on the way to the backend; {@code null} if it stays
     * @param target      the address the proxy sends it to
     */
    public record PrefixProposal(String prefix, String application, String rewrite, String target) {
    }

    /**
     * Tells whether an application failed for another reason than its input.
     *
     * @return {@code true} with such a failure
     */
    public boolean failed() {
        return applications.stream().anyMatch(application -> application.failure() != null
            && !application.invalidInput());
    }

    /**
     * Tells whether an application could not be analysed because of its input, e.g. a base package that cannot be
     * determined.
     *
     * @return {@code true} with such a failure
     */
    public boolean invalidInput() {
        return applications.stream().anyMatch(ApplicationAnalysis::invalidInput);
    }

    /**
     * Tells whether an application got a partial proposal.
     *
     * @return {@code true} with a partial proposal
     */
    public boolean partial() {
        return applications.stream().anyMatch(application -> application.result() != null
            && application.result().partial());
    }

    /**
     * Result of one application: either the analysis or the failure.
     *
     * @param name         name of the application
     * @param output       output directory of the application
     * @param result       the analysis, {@code null} after a failure
     * @param failure      the failure, {@code null} after an analysis
     * @param invalidInput {@code true} if the failure lies in the input of the analysis
     */
    public record ApplicationAnalysis(String name, Path output, AnalysisResult result, ApplicationFailure failure,
            boolean invalidInput) {

        /**
         * Checks that there is either a result or a failure.
         *
         * @param name         not {@code null}
         * @param output       any
         * @param result       result or {@code null}
         * @param failure      failure or {@code null}
         * @param invalidInput only with a failure
         */
        public ApplicationAnalysis {
            Objects.requireNonNull(name, "name");
            if ((result == null) == (failure == null) || invalidInput && failure == null) {
                throw new IllegalArgumentException("either result or failure: " + name);
            }
        }
    }
}
