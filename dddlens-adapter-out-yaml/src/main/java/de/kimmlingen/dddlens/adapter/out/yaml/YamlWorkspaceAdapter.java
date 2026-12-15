package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.comparison.port.out.WorkspaceTextPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.ExtensionOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.PluginSettings;
import de.kimmlingen.dddlens.application.workspace.port.out.WorkspacePort;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.context.Classification;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.diagram.ImageSettings;
import de.kimmlingen.dddlens.domain.system.ChannelUse;
import de.kimmlingen.dddlens.domain.system.DeclaredRelation;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.RelationKind;
import de.kimmlingen.dddlens.domain.system.SourceLocation;
import de.kimmlingen.dddlens.domain.system.SystemSettings;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ApplicationContracts;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.Build;
import de.kimmlingen.dddlens.domain.workspace.FixedState;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import de.kimmlingen.dddlens.domain.workspace.HttpWrapper;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.ProjectSource;
import de.kimmlingen.dddlens.domain.workspace.RepositorySource;
import de.kimmlingen.dddlens.domain.workspace.SourceSelection;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import de.kimmlingen.dddlens.domain.workspace.WorkspaceViolation;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Reads a workspace file (format version 1). Relative paths refer to the folder of the file. Syntax errors, unknown
 * keys, missing mandatory keys and broken workspace rules are reported with line and column.
 */
public class YamlWorkspaceAdapter implements WorkspacePort, WorkspaceTextPort {

    /** Supported format version. */
    public static final int SUPPORTED_VERSION = 1;

    /** Module of dddlens that analyses deliveries. */
    public static final String DEPLOYMENT_MODULE = "dddlens-deployment";

    /** Prefix of {@code config} for a configuration file in the repository of the application. */
    static final String IN_REPOSITORY = "repo:";

    private static final String CONFIG_FILE = "dddlens.yaml";

    private final ObjectMapper mapper = new ObjectMapper(YamlLocations.strictFactory())
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);

    /**
     * {@inheritDoc}.
     */
    @Override
    public Workspace load(final Path file) {
        final Path absolute = file.toAbsolutePath().normalize();
        if (!Files.isRegularFile(absolute)) {
            throw invalid("Workspace file not found: " + absolute, null);
        }
        final String text;
        try {
            text = Files.readString(absolute, StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw invalid("Cannot read " + absolute + ": " + e.getMessage(), e);
        }
        return parse(absolute, text);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Workspace parse(final Path file, final String text) {
        final Path absolute = file.toAbsolutePath().normalize();
        final WorkspaceDocument document;
        try {
            document = mapper.readValue(text, WorkspaceDocument.class);
        } catch (final JsonProcessingException e) {
            throw invalid(describe(absolute, e), e);
        }
        if (document.version() != SUPPORTED_VERSION) {
            throw invalid(absolute.getFileName() + ": unsupported format version " + document.version()
                + "; supported: " + SUPPORTED_VERSION, null);
        }
        final List<JsonLocation> locations = locations(text, "applications");
        final Path directory = absolute.getParent();
        // the folder of the copies, as the workspace will name it, for configurations inside a repository
        final Path checkouts = directory.resolve(document.checkouts() == null ? Workspace.DEFAULT_CHECKOUTS
            : Path.of(document.checkouts())).normalize();
        final List<Application> applications = new ArrayList<>();
        final List<ApplicationContracts> contracts = new ArrayList<>();
        for (int index = 0; index < document.applications().size(); index++) {
            final WorkspaceDocument.ApplicationDocument entry = document.applications().get(index);
            try {
                applications.add(toApplication(directory, checkouts, entry));
                contracts.add(new ApplicationContracts(entry.name(), apiSources(entry.apis()),
                    entry.channels() == null ? null : entry.channels().stream().map(channel ->
                        new ApplicationContracts.ChannelDeclaration(channel.key(), channel.contract())).toList(),
                    ProcessSourcesReader.read(directory, entry.processes()), apiSources(entry.consumesApis(),
                        "consumesApis")));
            } catch (final IllegalArgumentException e) {
                throw invalid(absolute.getFileName() + at(locations, index) + " (applications[" + index + "]): "
                    + e.getMessage(), e);
            }
        }
        final SystemSettings system = system(absolute, directory, text, document.system());
        final List<ExternalSystem> externals = externals(absolute, text, document.externalSystems());
        final List<DeclaredRelation> relations = relations(absolute, text, document.relations());
        final Workspace workspace;
        try {
            workspace = new Workspace(absolute, applications, system, externals, relations,
                document.checkouts() == null ? null : path(directory, document.checkouts()),
                new DocumentationSettingsReader(mapper, absolute.getFileName().toString(), text, true)
                    .read(document.documentation()).resolvedAgainst(directory), ui(document.ui()),
                frontends(absolute, directory, document.frontends(), document.frontends() == null ? List.of()
                    : locations(text, "frontends")), contracts, deployment(absolute, directory, text, document));
        } catch (final IllegalArgumentException e) {
            throw invalid(absolute.getFileName() + ": " + e.getMessage(), e);
        }
        final List<WorkspaceViolation> violations = workspace.validate();
        if (!violations.isEmpty()) {
            final Map<String, Integer> lastIndex = new HashMap<>();
            for (int index = 0; index < applications.size(); index++) {
                lastIndex.put(applications.get(index).name(), index);
            }
            throw invalid(violations.stream().map(violation -> absolute.getFileName()
                + (violation.application() == null ? "" : at(locations, lastIndex.get(violation.application())))
                + ": " + violation).collect(Collectors.joining("; ")), null);
        }
        return workspace;
    }

    private static Application toApplication(final Path directory, final Path checkouts,
            final WorkspaceDocument.ApplicationDocument doc) {
        final String name = doc.name();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        final ProjectSource project = project(directory, doc);
        final Path config = configFile(directory, checkouts, name, doc.config(), project);
        final OutputLocation output = doc.output() == null
            ? new OutputLocation(directory.resolve(name), false)
            : new OutputLocation(path(directory, doc.output()), true);
        final Build build = doc.build() == null ? null : new Build(path(directory, doc.build().directory()),
            doc.build().command(), duration(doc.build().timeout()));
        return new Application(name, doc.version(), coordinates(doc.analysis()), coordinates(doc.classpath()),
            config, output, build, doc.strict() != null && doc.strict(), doc.pathPrefix(),
            classification(doc.classification()), project, doc.basePackage(), doc.system());
    }

    /**
     * The configuration file of an application: by default {@code <name>/dddlens.yaml} next to the workspace file,
     * a path relative to the workspace file, or with the prefix {@value #IN_REPOSITORY} a path in the repository of
     * the application: in the copy of a {@code repository}, else in the project directory. A run of a fixed state
     * moves it into the copy of that state. The one place that resolves where a configuration lies.
     *
     * @param directory folder of the workspace file
     * @param checkouts folder of the copies of the repositories
     * @param name      name of the application
     * @param config    the value of {@code config}, or {@code null}
     * @param project   project directory or repository of the application
     * @return the absolute configuration file
     */
    static Path configFile(final Path directory, final Path checkouts, final String name, final String config,
            final ProjectSource project) {
        if (config == null) {
            return directory.resolve(name).resolve(CONFIG_FILE);
        }
        if (!config.startsWith(IN_REPOSITORY)) {
            return path(directory, config);
        }
        final String inside = config.substring(IN_REPOSITORY.length()).strip();
        if (inside.isEmpty() || inside.startsWith("/") || inside.startsWith("\\") || Path.of(inside).isAbsolute()) {
            throw new IllegalArgumentException("config " + IN_REPOSITORY + " needs a relative path in the repository, "
                + "e.g. " + IN_REPOSITORY + CONFIG_FILE);
        }
        final Path root = project.repository() != null ? checkouts.resolve(project.repository().checkoutPath())
            : project.directory();
        if (root == null) {
            throw new IllegalArgumentException("config " + config + " needs a repository or a directory");
        }
        return root.resolve(inside).normalize();
    }

    /**
     * Reads project directory, repository and the choice between classes and sources; a directory next to a
     * repository is a folder inside its copy.
     */
    private static ProjectSource project(final Path directory, final WorkspaceDocument.ApplicationDocument doc) {
        final SourceSelection selection = doc.source() == null ? null : SourceSelection.ofFileName(doc.source())
            .orElseThrow(() -> new IllegalArgumentException("unknown source '" + doc.source()
                + "'; known: auto, classes, sources"));
        if (doc.repository() == null) {
            final boolean fixed = doc.commit() != null && !doc.commit().isBlank()
                || doc.tag() != null && !doc.tag().isBlank();
            if (fixed && doc.directory() == null) {
                throw new IllegalArgumentException("commit and tag need a directory or a repository");
            }
            return new ProjectSource(doc.directory() == null ? null : path(directory, doc.directory()), null, null,
                selection, doc.excludeModules(), fixed ? new FixedState(doc.commit(), doc.tag()) : null);
        }
        if (doc.commit() != null || doc.tag() != null) {
            throw new IllegalArgumentException("with a repository the state is given inside it: repository.commit or "
                + "repository.tag");
        }
        final RepositorySource repository = new RepositorySource(RepositorySource.resolved(doc.repository().url(),
            directory), doc.repository().commit(), doc.repository().tag());
        final Path inside = doc.directory() == null || doc.directory().isBlank() ? null
            : Path.of(doc.directory().strip());
        return new ProjectSource(null, repository, inside, selection, doc.excludeModules());
    }

    /**
     * Reads a classification; an unknown value names the known ones.
     */
    private static Classification classification(final String value) {
        if (value == null) {
            return null;
        }
        return Classification.ofFileName(value).orElseThrow(() -> new IllegalArgumentException(
            "unknown classification '" + value + "'; known: " + Classification.fileNames()));
    }

    private SystemSettings system(final Path file, final Path directory, final String text,
            final WorkspaceDocument.SystemDocument doc) {
        if (doc == null) {
            return SystemSettings.defaults(directory);
        }
        if (doc.language() != null && !List.of("de", "en").contains(doc.language().strip())) {
            throw invalid(file.getFileName() + " (system.language): unsupported language '" + doc.language()
                + "'; supported: de, en", null);
        }
        try {
            final boolean explicit = doc.output() != null;
            final OutputSettingsReader reader = new OutputSettingsReader(mapper, file.getFileName().toString(), text,
                "system");
            final List<String> formats = reader.formats(doc.formats());
            final ImageSettings images = reader.images(doc.svg());
            return new SystemSettings(explicit ? path(directory, doc.output())
                : directory.resolve(SystemSettings.DEFAULT_OUTPUT), explicit, doc.language(),
                doc.strict() != null && doc.strict(), formats, images, reader.page(doc.page(), formats, images, null),
                doc.useCaseDepth() == null ? SystemSettings.DEFAULT_USE_CASE_DEPTH : doc.useCaseDepth());
        } catch (final IllegalArgumentException e) {
            throw invalid(file.getFileName() + " (system): " + e.getMessage(), e);
        }
    }

    private List<ExternalSystem> externals(final Path file, final String text,
            final List<WorkspaceDocument.ExternalSystemDocument> docs) {
        if (docs == null) {
            return List.of();
        }
        final List<JsonLocation> locations = locations(text, "externalSystems");
        final List<ExternalSystem> result = new ArrayList<>();
        for (int index = 0; index < docs.size(); index++) {
            final WorkspaceDocument.ExternalSystemDocument doc = docs.get(index);
            final String position = file.getFileName() + at(locations, index) + " (externalSystems[" + index + "]): ";
            final ExternalSystem.Kind kind = ExternalSystem.Kind.ofFileName(doc.kind()).orElseThrow(() -> invalid(
                position + "unknown kind '" + doc.kind() + "'; known: frontend, partner, database", null));
            final SystemStatus status = doc.status() == null ? SystemStatus.ACTIVE : SystemStatus.ofFileName(
                doc.status()).orElseThrow(() -> invalid(position + "unknown status '" + doc.status() + "'; known: "
                    + SystemStatus.fileNames(), null));
            try {
                result.add(new ExternalSystem(doc.name(), kind, doc.description(),
                    classification(doc.classification()), status, channelUses(doc.sends()),
                    channelUses(doc.receives()), doc.system()));
            } catch (final IllegalArgumentException e) {
                throw invalid(position + e.getMessage(), e);
            }
        }
        return result;
    }

    private List<DeclaredRelation> relations(final Path file, final String text,
            final List<WorkspaceDocument.RelationDocument> docs) {
        if (docs == null) {
            return List.of();
        }
        final List<JsonLocation> locations = locations(text, "relations");
        final List<DeclaredRelation> result = new ArrayList<>();
        for (int index = 0; index < docs.size(); index++) {
            final WorkspaceDocument.RelationDocument doc = docs.get(index);
            final String position = file.getFileName() + at(locations, index) + " (relations[" + index + "]): ";
            final RelationKind kind = doc.kind() == null ? null : RelationKind.ofFileName(doc.kind())
                .orElseThrow(() -> invalid(position + "unknown kind '" + doc.kind() + "'; known: "
                    + RelationKind.fileNames(), null));
            final SourceLocation location = index < locations.size()
                ? new SourceLocation(locations.get(index).getLineNr(), locations.get(index).getColumnNr()) : null;
            try {
                result.add(new DeclaredRelation(doc.from(), doc.to(), doc.client(), doc.apiType(), kind,
                    doc.prefix(), location));
            } catch (final IllegalArgumentException e) {
                throw invalid(position + e.getMessage(), e);
            }
        }
        return result;
    }

    private static List<ArtifactCoordinate> coordinates(final List<String> texts) {
        return texts == null ? null : texts.stream().map(ArtifactCoordinate::parse).toList();
    }

    private static Path path(final Path directory, final String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("path must not be blank");
        }
        try {
            return directory.resolve(text.strip()).normalize();
        } catch (final InvalidPathException e) {
            throw new IllegalArgumentException("invalid path '" + text + "'", e);
        }
    }

    /**
     * Parses a time limit such as {@code 90s}, {@code 20m}, {@code 1h} or {@code 1h30m}.
     *
     * @param text the time limit; {@code null} for none
     * @return the duration or {@code null}
     * @throws IllegalArgumentException for any other form
     */
    static Duration duration(final String text) {
        return text == null ? null : Build.parseTimeout(text);
    }

    /**
     * Positions of the entries of a top-level list such as {@code applications}.
     */
    private List<JsonLocation> locations(final String text, final String key) {
        return YamlLocations.entries(mapper, text, key);
    }

    /**
     * Reads the section {@code plugins} of a workspace file: the extensions to load and those to switch off. Jars are
     * named relative to the folder of the file.
     *
     * @param file the workspace file
     * @return the settings; {@link PluginSettings#NONE} without the section
     * @throws DddlensException if the file cannot be read
     */
    public PluginSettings plugins(final Path file) {
        final Path absolute = file.toAbsolutePath().normalize();
        final String text;
        try {
            text = Files.readString(absolute, StandardCharsets.UTF_8);
        } catch (final IOException e) {
            throw invalid("Cannot read " + absolute + ": " + e.getMessage(), e);
        }
        final WorkspaceDocument document;
        try {
            document = mapper.readValue(text, WorkspaceDocument.class);
        } catch (final JsonProcessingException e) {
            throw invalid(describe(absolute, e), e);
        }
        if (document.deployments() != null) {
            // the analysis of deliveries lives in a module of its own, loaded only for a workspace that needs it
            return pluginsOf(document, absolute).demanding(DEPLOYMENT_MODULE);
        }
        return pluginsOf(document, absolute);
    }

    private PluginSettings pluginsOf(final WorkspaceDocument document, final Path absolute) {
        if (document.plugins() == null) {
            return PluginSettings.NONE;
        }
        final Path directory = absolute.getParent();
        final List<PluginSettings.Plugin> load = new ArrayList<>();
        if (document.plugins().load() != null) {
            for (final PluginsDocument.Entry entry : document.plugins().load()) {
                if (entry == null || entry.artifact() == null || entry.artifact().isBlank()) {
                    throw invalid(absolute.getFileName() + " (plugins.load): an entry needs an artifact", null);
                }
                final String artifact = entry.artifact().trim();
                final boolean jar = artifact.toLowerCase(Locale.ROOT).endsWith(".jar");
                load.add(new PluginSettings.Plugin(jar ? directory.resolve(artifact).normalize().toString() : artifact,
                    entry.repository(), ExtensionOrigin.WORKSPACE));
            }
        }
        return new PluginSettings(load, document.plugins().disable() == null ? null
            : new LinkedHashSet<>(document.plugins().disable()));
    }

    /**
     * Reads descriptions of interfaces: each a path relative to the workspace file or a map with {@code artifact} or
     * {@code url}.
     */
    private static List<ApiSource> apiSources(final List<JsonNode> entries) {
        return apiSources(entries, "apis");
    }

    /**
     * Reads descriptions of interfaces under a key; an invalid entry names the key.
     */
    private static List<ApiSource> apiSources(final List<JsonNode> entries, final String key) {
        final List<ApiSource> apis = new ArrayList<>();
        for (final JsonNode api : entries == null ? List.<JsonNode>of() : entries) {
            if (api.isTextual()) {
                apis.add(new ApiSource(ApiSource.Kind.FILE, api.asText()));
            } else if (api.isObject() && api.size() == 1 && api.path("artifact").isTextual()) {
                apis.add(new ApiSource(ApiSource.Kind.ARTIFACT, api.path("artifact").asText()));
            } else if (api.isObject() && api.size() == 1 && api.path("url").isTextual()) {
                apis.add(new ApiSource(ApiSource.Kind.URL, api.path("url").asText()));
            } else {
                throw new IllegalArgumentException("an entry of " + key + " is a path or a map with artifact or url: "
                    + api);
            }
        }
        return apis;
    }

    private static List<ChannelUse> channelUses(final List<WorkspaceDocument.ChannelUseDocument> entries) {
        return entries == null ? List.of() : entries.stream()
            .map(entry -> new ChannelUse(entry.contract(), entry.subscription())).toList();
    }

    /** Reads the deliveries, the files of the catalogue and the hints of the applications. */
    private DeploymentSettings deployment(final Path file, final Path directory, final String text,
            final WorkspaceDocument document) {
        final Map<String, DeploymentsDocument.HintsDocument> hints = new java.util.LinkedHashMap<>();
        document.applications().forEach(entry -> hints.put(entry.name(), entry.deployment()));
        return new DeploymentSettingsReader(mapper, file.getFileName().toString(), text, directory)
            .read(document.deployments(), document.catalogs(), hints);
    }

    /**
     * Reads the frontends: directories relative to the workspace file, descriptions of interfaces as a path or as a
     * map with {@code artifact} or {@code url}.
     */
    private static List<Frontend> frontends(final Path file, final Path directory,
            final List<WorkspaceDocument.FrontendDocument> documents, final List<JsonLocation> locations) {
        final List<Frontend> frontends = new ArrayList<>();
        if (documents == null) {
            return frontends;
        }
        for (int index = 0; index < documents.size(); index++) {
            final WorkspaceDocument.FrontendDocument document = documents.get(index);
            final String at = file.getFileName() + at(locations, index) + " (frontends[" + index + "]): ";
            final List<ApiSource> apis;
            try {
                apis = apiSources(document.apis());
            } catch (final IllegalArgumentException e) {
                throw invalid(at + e.getMessage(), e);
            }
            final List<PrefixMapping> prefixes = document.prefixes() == null ? List.of() : document.prefixes()
                .stream().map(prefix -> new PrefixMapping(prefix.prefix(), prefix.application(), prefix.rewrite()))
                .toList();
            final List<HttpWrapper> wrappers = document.httpWrappers() == null ? List.of() : document.httpWrappers()
                .stream().map(wrapper -> new HttpWrapper(wrapper.className(), wrapper.method(), wrapper.verb(),
                    wrapper.url() == null ? 0 : wrapper.url())).toList();
            try {
                if (document.repository() != null) {
                    // the folder of the frontend inside the copy of its repository; the root without directory
                    frontends.add(new Frontend(document.name(), Path.of(document.directory() == null ? ""
                        : document.directory().strip()), apis, prefixes, wrappers, new RepositorySource(
                            RepositorySource.resolved(document.repository().url(), directory),
                            document.repository().commit(),
                            document.repository().tag()), document.system()));
                } else if (document.directory() == null) {
                    throw new IllegalArgumentException("a frontend needs a directory or a repository");
                } else {
                    frontends.add(new Frontend(document.name(), path(directory, document.directory()), apis,
                        prefixes, wrappers, null, document.system()));
                }
            } catch (final IllegalArgumentException e) {
                throw invalid(at + e.getMessage(), e);
            }
        }
        return frontends;
    }

    private static UiSettings ui(final WorkspaceDocument.UiDocument ui) {
        if (ui == null) {
            return UiSettings.DEFAULT;
        }
        return new UiSettings(ui.recording() == null || ui.recording(), ui.quickRun() == null || ui.quickRun(),
            ui.commitMessage());
    }

    private static String at(final List<JsonLocation> locations, final Integer index) {
        if (index == null || index >= locations.size()) {
            return "";
        }
        final JsonLocation location = locations.get(index);
        return " at line " + location.getLineNr() + ", column " + location.getColumnNr();
    }

    private static String describe(final Path file, final JsonProcessingException e) {
        final JsonLocation location = e.getLocation();
        final String position = location == null ? ""
            : " at line " + location.getLineNr() + ", column " + location.getColumnNr();
        final String reason = YamlLocations.reason(e);
        final String path = e instanceof JsonMappingException mapping ? keyPath(mapping) : "";
        return file.getFileName() + position + (path.isEmpty() ? "" : " (" + path + ")") + ": " + reason;
    }

    private static String keyPath(final JsonMappingException e) {
        final StringBuilder path = new StringBuilder();
        for (final JsonMappingException.Reference reference : e.getPath()) {
            if (reference.getFieldName() != null) {
                path.append(path.isEmpty() ? "" : ".").append(reference.getFieldName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    private static DddlensException invalid(final String message, final Throwable cause) {
        return cause == null ? new DddlensException(DddlensException.INVALID_WORKSPACE, message)
            : new DddlensException(DddlensException.INVALID_WORKSPACE, message, cause);
    }
}
