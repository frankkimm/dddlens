package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.application.workspace.model.RepositorySettings;
import de.kimmlingen.dddlens.application.workspace.port.out.ProjectStructurePort;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import eu.maveniverse.maven.mima.context.Context;
import eu.maveniverse.maven.mima.context.Runtime;
import eu.maveniverse.maven.mima.context.Runtimes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.function.Supplier;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.model.Resource;
import org.apache.maven.model.building.DefaultModelBuilderFactory;
import org.apache.maven.model.building.DefaultModelBuildingRequest;
import org.apache.maven.model.building.ModelBuilder;
import org.apache.maven.model.building.ModelBuildingException;
import org.apache.maven.model.building.ModelBuildingRequest;
import org.apache.maven.model.building.ModelCache;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.graph.Exclusion;
import org.eclipse.aether.repository.RemoteRepository;

/**
 * Reads the modules of a Maven project from the effective models of its POMs and resolves the dependencies outside
 * the project with the settings of the user, without building the project. Modules of the project are never taken
 * from a repository: they are left out of the resolution and come from the project directory.
 *
 * <p>A folder without {@code pom.xml} that holds a Gradle build is read by a {@link GradleProjectStructureReader}
 * from the text of its build scripts, with the same settings of the user; Gradle itself never runs.
 */
public class MavenProjectStructureAdapter implements ProjectStructurePort {

    /** Scopes a compilation of the main sources sees. */
    private static final Set<String> MAIN_SCOPES = Set.of("compile", "provided", "runtime", "system");

    private static final String COMPILER_PLUGIN = "org.apache.maven.plugins:maven-compiler-plugin";
    private static final String BUILD_HELPER = "org.codehaus.mojo:build-helper-maven-plugin";

    private final Supplier<Runtime> runtime;
    private final ModelBuilder modelBuilder = new DefaultModelBuilderFactory().newInstance();

    /**
     * Creates the adapter with the standalone runtime of MIMA.
     */
    public MavenProjectStructureAdapter() {
        this(Runtimes.INSTANCE::getRuntime);
    }

    /**
     * Creates the adapter with a given runtime.
     *
     * @param runtime supplier of the runtime
     */
    MavenProjectStructureAdapter(final Supplier<Runtime> runtime) {
        this.runtime = runtime;
    }

    /** {@inheritDoc}. */
    @Override
    public ProjectStructure read(final Path projectDirectory, final RepositorySettings repository) {
        final Path root = projectDirectory.toAbsolutePath().normalize();
        final Path pom = root.resolve("pom.xml");
        final boolean gradle = !Files.isRegularFile(pom) && GradleProjectStructureReader.isGradleProject(root);
        if (!Files.isRegularFile(pom) && !gradle) {
            throw new DddlensException(DddlensException.INVALID_PROJECT,
                "project directory " + root + " has neither a pom.xml nor a Gradle build");
        }
        try (Context context = runtime.get().create(MimaContexts.overrides(repository))) {
            final RepositorySystem system = context.repositorySystem();
            final RepositorySystemSession session = context.repositorySystemSession();
            if (gradle) {
                return new GradleProjectStructureReader(system, session, context.remoteRepositories()).read(root);
            }
            final ProjectModelResolver resolver = new ProjectModelResolver(system, session,
                context.remoteRepositories());
            final Map<Path, Model> models = new LinkedHashMap<>();
            // parents and imported BOMs are shared by the modules; they are read once per project
            collect(pom, resolver, models, new SharedModelCache());
            final List<ProjectModule> modules = new ArrayList<>();
            models.forEach((file, model) -> modules.add(module(file.getParent(), model)));
            final Set<String> reactor = new LinkedHashSet<>();
            modules.forEach(module -> reactor.add(module.coordinate().key()));
            final ProjectDependencies dependencies = resolve(system, session, context.remoteRepositories(),
                models.values(), reactor);
            return new ProjectStructure(root, modules, dependencies.files(), dependencies.unresolved());
        } catch (final DddlensException e) {
            throw e;
        } catch (final RuntimeException e) {
            throw new DddlensException(DddlensException.INVALID_PROJECT,
                "cannot read the project in " + root + ": " + MimaContexts.rootMessage(e), e);
        }
    }

    private void collect(final Path pom, final ProjectModelResolver resolver, final Map<Path, Model> models,
            final ModelCache cache) {
        final Path file = pom.toAbsolutePath().normalize();
        if (models.containsKey(file)) {
            return;
        }
        final Model model = effectiveModel(file, resolver, cache);
        models.put(file, model);
        for (final String module : model.getModules()) {
            Path child = file.getParent().resolve(module).normalize();
            if (Files.isDirectory(child)) {
                child = child.resolve("pom.xml");
            }
            if (Files.isRegularFile(child)) {
                collect(child, resolver, models, cache);
            }
        }
    }

    private Model effectiveModel(final Path pom, final ProjectModelResolver resolver, final ModelCache cache) {
        final DefaultModelBuildingRequest request = new DefaultModelBuildingRequest();
        request.setPomFile(pom.toFile());
        request.setValidationLevel(ModelBuildingRequest.VALIDATION_LEVEL_MINIMAL);
        request.setProcessPlugins(false);
        request.setTwoPhaseBuilding(false);
        request.setLocationTracking(false);
        final Properties system = new Properties();
        system.putAll(System.getProperties());
        request.setSystemProperties(system);
        request.setModelResolver(resolver.newCopy());
        request.setModelCache(cache);
        try {
            return modelBuilder.build(request).getEffectiveModel();
        } catch (final ModelBuildingException e) {
            throw new DddlensException(DddlensException.INVALID_PROJECT,
                "cannot build the effective model of " + pom + ": " + firstProblem(e), e);
        }
    }

    private static ProjectModule module(final Path directory, final Model model) {
        final Build build = model.getBuild() == null ? new Build() : model.getBuild();
        final List<Path> sources = new ArrayList<>();
        addExisting(sources, directory, build.getSourceDirectory());
        for (final String extra : helperSources(build)) {
            addExisting(sources, directory, extra);
        }
        final List<Path> resources = new ArrayList<>();
        for (final Resource resource : build.getResources()) {
            // A resource folder that is the module folder itself or above it only picks single files such as a
            // licence; copying it would copy the whole project.
            if (resource.getDirectory() != null
                && !directory.startsWith(directory.resolve(resource.getDirectory().strip()).normalize())) {
                addExisting(resources, directory, resource.getDirectory());
            }
        }
        final Path output = directory.resolve(build.getOutputDirectory() == null ? "target/classes"
            : build.getOutputDirectory()).normalize();
        final ArtifactCoordinate coordinate = new ArtifactCoordinate(model.getGroupId(), model.getArtifactId(),
            model.getVersion());
        return new ProjectModule(coordinate, directory, sources, resources, output, release(model),
            model.getProperties().getProperty("project.build.sourceEncoding"), model.getPackaging());
    }

    private static String release(final Model model) {
        final Properties properties = model.getProperties();
        for (final String key : List.of("maven.compiler.release", "maven.compiler.source")) {
            final String value = properties.getProperty(key);
            if (value != null && !value.isBlank() && !value.contains("${")) {
                return value;
            }
        }
        return compilerSetting(model, "release").or(() -> compilerSetting(model, "source")).orElse(null);
    }

    private static Optional<String> compilerSetting(final Model model, final String name) {
        final Build build = model.getBuild();
        if (build == null) {
            return Optional.empty();
        }
        final List<Plugin> plugins = new ArrayList<>(build.getPlugins());
        if (build.getPluginManagement() != null) {
            plugins.addAll(build.getPluginManagement().getPlugins());
        }
        return plugins.stream().filter(plugin -> COMPILER_PLUGIN.equals(plugin.getKey()))
            .map(plugin -> child(plugin.getConfiguration(), name)).flatMap(Optional::stream)
            .filter(value -> !value.contains("${")).findFirst();
    }

    private static List<String> helperSources(final Build build) {
        final List<String> sources = new ArrayList<>();
        for (final Plugin plugin : build.getPlugins()) {
            if (!BUILD_HELPER.equals(plugin.getKey())) {
                continue;
            }
            for (final PluginExecution execution : plugin.getExecutions()) {
                if (execution.getGoals().contains("add-source")
                    && execution.getConfiguration() instanceof Xpp3Dom configuration
                    && configuration.getChild("sources") != null) {
                    for (final Xpp3Dom source : configuration.getChild("sources").getChildren("source")) {
                        sources.add(source.getValue());
                    }
                }
            }
        }
        return sources;
    }

    private static Optional<String> child(final Object configuration, final String name) {
        if (configuration instanceof Xpp3Dom dom && dom.getChild(name) != null
            && dom.getChild(name).getValue() != null) {
            return Optional.of(dom.getChild(name).getValue().strip());
        }
        return Optional.empty();
    }

    private static void addExisting(final List<Path> paths, final Path directory, final String folder) {
        if (folder == null || folder.isBlank()) {
            return;
        }
        final Path path = directory.resolve(folder.strip()).normalize();
        if (Files.isDirectory(path) && !paths.contains(path)) {
            paths.add(path);
        }
    }

    private static ProjectDependencies resolve(final RepositorySystem system, final RepositorySystemSession session,
            final List<RemoteRepository> remote, final Iterable<Model> models, final Set<String> reactor) {
        final List<Dependency> direct = new ArrayList<>();
        final Map<String, Dependency> managed = new LinkedHashMap<>();
        final List<RemoteRepository> repositories = new ArrayList<>(remote);
        final Set<String> added = new LinkedHashSet<>();
        for (final Model model : models) {
            model.getRepositories().forEach(repository -> repositories.add(ProjectModelResolver.remote(repository)));
            if (model.getDependencyManagement() != null) {
                for (final org.apache.maven.model.Dependency dependency
                        : model.getDependencyManagement().getDependencies()) {
                    managed.putIfAbsent(key(dependency), dependency(dependency));
                }
            }
            for (final org.apache.maven.model.Dependency dependency : model.getDependencies()) {
                final String scope = dependency.getScope() == null ? "compile" : dependency.getScope();
                if (!MAIN_SCOPES.contains(scope)
                    || reactor.contains(dependency.getGroupId() + ":" + dependency.getArtifactId())
                    || dependency.getVersion() == null || !added.add(key(dependency))) {
                    continue;
                }
                direct.add(dependency(dependency));
            }
        }
        return ProjectDependencies.resolve(system, session, repositories, direct, List.copyOf(managed.values()),
            List.of());
    }

    private static Dependency dependency(final org.apache.maven.model.Dependency dependency) {
        final Artifact artifact = new DefaultArtifact(dependency.getGroupId(), dependency.getArtifactId(),
            dependency.getClassifier(), dependency.getType() == null ? "jar" : extension(dependency.getType()),
            dependency.getVersion());
        final List<Exclusion> exclusions = dependency.getExclusions().stream()
            .map(exclusion -> new Exclusion(exclusion.getGroupId(), exclusion.getArtifactId(), "*", "*")).toList();
        return new Dependency(artifact, dependency.getScope(), dependency.isOptional(), exclusions);
    }

    private static String extension(final String type) {
        return switch (type) {
            case "test-jar", "ejb", "ejb-client", "maven-plugin" -> "jar";
            default -> type;
        };
    }

    private static String key(final org.apache.maven.model.Dependency dependency) {
        return dependency.getGroupId() + ":" + dependency.getArtifactId() + ":"
            + (dependency.getType() == null ? "jar" : dependency.getType()) + ":"
            + (dependency.getClassifier() == null ? "" : dependency.getClassifier());
    }

    private static String firstProblem(final ModelBuildingException e) {
        return e.getProblems().isEmpty() ? e.getMessage() : e.getProblems().getFirst().getMessage();
    }

    /**
     * Keeps the models the builder asks to keep, e.g. parents and imported BOMs, for the modules of one project.
     */
    private static final class SharedModelCache implements ModelCache {

        private final Map<String, Object> entries = new HashMap<>();

        @Override
        public void put(final String groupId, final String artifactId, final String version, final String tag,
                final Object data) {
            entries.put(groupId + ':' + artifactId + ':' + version + ':' + tag, data);
        }

        @Override
        public Object get(final String groupId, final String artifactId, final String version, final String tag) {
            return entries.get(groupId + ':' + artifactId + ':' + version + ':' + tag);
        }
    }
}
