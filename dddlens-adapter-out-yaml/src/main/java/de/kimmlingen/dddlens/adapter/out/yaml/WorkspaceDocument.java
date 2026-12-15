package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * Structure of a workspace file as read by Jackson. Unknown keys are rejected; mandatory keys are marked
 * {@code required}.
 *
 * @param version         format version
 * @param system          settings of the system overview
 * @param applications    documented applications
 * @param externalSystems external systems of the system
 * @param relations       declared relationships
 * @param checkouts       folder for fetched repositories
 * @param documentation   documentation pages next to handwritten documentation
 * @param ui              settings of the web UI
 * @param plugins         extensions to load and to switch off
 * @param frontends       frontends of the system
 * @param deployments     deliveries of the applications
 * @param catalogs        further files of the software catalogue
 */
record WorkspaceDocument(
        @JsonProperty(required = true) Integer version,
        SystemDocument system,
        @JsonProperty(required = true) List<ApplicationDocument> applications,
        List<ExternalSystemDocument> externalSystems,
        List<RelationDocument> relations,
        String checkouts,
        DocumentationDocument documentation,
        UiDocument ui,
        PluginsDocument plugins,
        List<FrontendDocument> frontends,
        DeploymentsDocument deployments,
        List<String> catalogs) {

    /**
     * A frontend.
     *
     * @param name         name of the frontend
     * @param directory    project directory, relative to the workspace file; with a repository the folder inside it
     * @param apis         descriptions of interfaces: a path, or a map with {@code artifact} or {@code url}
     * @param prefixes     which application serves which prefix
     * @param httpWrappers classes that wrap HTTP requests
     * @param repository   repository dddlens fetches the frontend from at a fixed state
     * @param system       the system the frontend belongs to; optional
     */
    record FrontendDocument(@JsonProperty(required = true) String name, String directory, List<JsonNode> apis,
            List<PrefixDocument> prefixes, List<HttpWrapperDocument> httpWrappers, RepositoryDocument repository,
            String system) {
    }

    /**
     * A prefix of the addresses of a frontend and the application that serves it.
     *
     * @param prefix      the prefix
     * @param application name of the application
     * @param rewrite     what replaces the prefix on the way to the backend; empty to remove it
     */
    record PrefixDocument(@JsonProperty(required = true) String prefix,
            @JsonProperty(required = true) String application, String rewrite) {
    }

    /**
     * A class that wraps HTTP requests.
     *
     * @param className name of the class
     * @param method    name of the method
     * @param verb      the HTTP method it sends
     * @param url       index of the argument that holds the address
     */
    record HttpWrapperDocument(@JsonProperty(value = "class", required = true) String className,
            @JsonProperty(required = true) String method, @JsonProperty(required = true) String verb,
            Integer url) {
    }

    /**
     * Settings of the web UI; runs ignore them.
     *
     * @param recording     record full runs from the web UI as a commit
     * @param quickRun      run quickly after a correction
     * @param commitMessage template of the commit message
     */
    record UiDocument(Boolean recording, Boolean quickRun, String commitMessage) {
    }

    /**
     * Repository that dddlens fetches for an application.
     *
     * @param url    address of the repository
     * @param commit full hash of the commit
     * @param tag    tag instead of a commit
     */
    record RepositoryDocument(@JsonProperty(required = true) String url, String commit, String tag) {
    }

    /**
     * Settings of the system overview.
     *
     * @param output   output directory
     * @param language language of the labels
     * @param strict   findings of the system count as errors
     * @param formats  formats of the system diagrams
     * @param svg      rendering of the images
     * @param page     diagram page
     * @param useCaseDepth how far the views of the use cases continue into other applications
     */
    record SystemDocument(String output, String language, Boolean strict, List<String> formats,
            ConfigurationDocument.SvgDocument svg, ConfigurationDocument.PageDocument page, Integer useCaseDepth) {
    }

    /**
     * One application.
     *
     * @param name       unique name
     * @param version    version of artifacts without an own one
     * @param analysis   analysed artifacts
     * @param classpath  further artifacts for the class path
     * @param config     configuration file
     * @param output     output directory
     * @param build      build before the analysis
     * @param strict     strict mode
     * @param pathPrefix path prefix under which other applications reach this one
     * @param classification core, supporting or generic; optional
     * @param directory  project directory; with a repository relative to its copy
     * @param source     auto, classes or sources
     * @param repository repository that dddlens fetches
     * @param basePackage base package the analysis takes instead of determining it; optional
     * @param excludeModules modules of the project left out of class path and module view, by artifact; optional
     * @param commit     with a project directory: fixed state as full hash; optional
     * @param tag        with a project directory: fixed state as tag; optional
     * @param apis       descriptions of interfaces the application implements or uses, as a path or a map with
     *                   {@code artifact} or {@code url}; optional
     * @param channels   channels of the code assigned to contract channels; optional
     * @param processes  further sources of process models: a path, or a map with {@code repository} and optional
     *                   {@code directory}, or with {@code artifact}; optional
     * @param deployment images and charts that belong to the application; optional
     * @param consumesApis descriptions of HTTP operations the application uses, in the forms of {@code apis};
     *                   optional
     * @param system     the system the application belongs to, e.g. a product system of the catalogue; optional
     */
    record ApplicationDocument(
            @JsonProperty(required = true) String name,
            String version,
            List<String> analysis,
            List<String> classpath,
            String config,
            String output,
            BuildDocument build,
            Boolean strict,
            String pathPrefix,
            String classification,
            String directory,
            String source,
            RepositoryDocument repository,
            String basePackage,
            List<String> excludeModules,
            String commit,
            String tag,
            List<JsonNode> apis,
            List<ChannelDocument> channels,
            List<JsonNode> processes,
            DeploymentsDocument.HintsDocument deployment,
            List<JsonNode> consumesApis,
            String system) {
    }

    /**
     * Channel of the code assigned to a contract channel.
     *
     * @param key      configuration key or constant name in the code
     * @param contract contract channel, {@code channel} or {@code specification#channel}
     */
    record ChannelDocument(@JsonProperty(required = true) String key,
            @JsonProperty(required = true) String contract) {
    }

    /**
     * Contract channel an external system sends to or receives from.
     *
     * @param contract     contract channel, {@code channel} or {@code specification#channel}
     * @param subscription subscription the system reads through; optional
     */
    record ChannelUseDocument(@JsonProperty(required = true) String contract, String subscription) {
    }

    /**
     * Build section.
     *
     * @param directory project directory
     * @param command   command
     * @param timeout   time limit such as {@code 90s}, {@code 20m} or {@code 1h}
     */
    record BuildDocument(
            @JsonProperty(required = true) String directory,
            @JsonProperty(required = true) String command,
            String timeout) {
    }

    /**
     * External system.
     *
     * @param name        unique name
     * @param kind        {@code frontend}, {@code partner} or {@code database}
     * @param description description
     * @param classification core, supporting or generic; optional
     * @param directory  project directory; with a repository relative to its copy
     * @param source     auto, classes or sources
     * @param repository repository that dddlens fetches
     * @param status         active or planned; optional
     * @param sends          contract channels the system sends to; optional
     * @param receives       contract channels the system receives from; optional
     */
    record ExternalSystemDocument(
            @JsonProperty(required = true) String name,
            @JsonProperty(required = true) String kind,
            String description,
            String classification,
            String status,
            List<ChannelUseDocument> sends,
            List<ChannelUseDocument> receives,
            String system) {
    }

    /**
     * Declared relationship.
     *
     * @param from      using application or external system
     * @param to        offering application or external system
     * @param client    client of the using application
     * @param apiType   offered interface of the target application (key {@code interface})
     * @param kind      kind of the relationship
     * @param prefix    path prefix
     */
    record RelationDocument(
            @JsonProperty(required = true) String from,
            @JsonProperty(required = true) String to,
            String client,
            @JsonProperty("interface") String apiType,
            String kind,
            String prefix) {
    }
}
