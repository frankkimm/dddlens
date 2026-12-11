package de.kimmlingen.dddlens.adapter.out.maven;

import de.kimmlingen.dddlens.adapter.out.maven.GradleScripts.Block;
import de.kimmlingen.dddlens.adapter.out.maven.GradleVersionCatalog.Library;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.workspace.model.ProjectModule;
import de.kimmlingen.dddlens.application.workspace.model.ProjectStructure;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.maven.model.Model;
import org.apache.maven.model.building.DefaultModelBuilderFactory;
import org.apache.maven.model.building.DefaultModelBuildingRequest;
import org.apache.maven.model.building.FileModelSource;
import org.apache.maven.model.building.ModelBuilder;
import org.apache.maven.model.building.ModelBuildingException;
import org.apache.maven.model.building.ModelBuildingRequest;
import org.apache.maven.model.resolution.UnresolvableModelException;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;

/**
 * Reads the modules of a Gradle build from the text of its settings and build scripts, Groovy or Kotlin, without
 * running Gradle, and resolves the dependencies outside the build like those of a Maven project.
 *
 * <p>What is read: the projects of {@code settings.gradle[.kts]} ({@code include}, renamed projects, other project
 * folders), group, version and language level of each project, also from {@code allprojects} and
 * {@code subprojects} of the root script and from {@code gradle.properties}, and the dependencies of the
 * configurations {@code implementation}, {@code api}, {@code compileOnly} and {@code compileOnlyApi} as coordinates,
 * maps, entries of the version catalog {@code gradle/libs.versions.toml} or other projects. Versions left out come
 * from platforms ({@code platform(...)}, {@code enforcedPlatform(...)}), from {@code constraints}, from BOMs of the
 * dependency management plugin and from the BOM of the Spring Boot plugin. Sources, resources and class folder follow
 * the conventions of Gradle. Build logic of {@code buildSrc} and of plugins is not read; what cannot be read from the
 * text is named as not resolved.
 *
 * <p>If the folder lies inside a Gradle build, the settings, properties and catalog of that build apply; its modules
 * are the projects in the folder. Projects of the build outside the folder are no modules: they are taken from a
 * repository if their version is known, and their own dependencies are resolved with them.
 */
final class GradleProjectStructureReader {

    /** Build scripts of a project, the Groovy one first. */
    private static final List<String> BUILD_FILES = List.of("build.gradle", "build.gradle.kts");

    /** Settings scripts of a build, the Groovy one first. */
    private static final List<String> SETTINGS_FILES = List.of("settings.gradle", "settings.gradle.kts");

    /** Configurations whose dependencies the compilation of the main sources sees. */
    private static final Set<String> CONFIGURATIONS = Set.of("implementation", "api", "compileOnly",
        "compileOnlyApi");

    /** Configurations whose dependencies a consumer of a project gets with it. */
    private static final Set<String> TRANSITIVE = Set.of("implementation", "api", "compileOnlyApi");

    private static final String BOOT_PLUGIN = "org.springframework.boot";
    private static final String DEPENDENCY_MANAGEMENT_PLUGIN = "io.spring.dependency-management";
    private static final String BOOT_BOM = "org.springframework.boot:spring-boot-dependencies";
    private static final String UNSPECIFIED = "unspecified";

    private static final Pattern DECLARATION = Pattern.compile(
        "(?<![\\w.$])(implementation|api|compileOnly|compileOnlyApi)\\b(?=\\s*[(\"'\\w])");
    private static final Pattern CONSTRAINT = Pattern.compile("(?<![\\w.$])([a-z][A-Za-z]*)\\b(?=\\s*[(\"'])");
    private static final Pattern INCLUDE = Pattern.compile("(?<![\\w.$])include\\b(?=\\s*[(\"'])");
    private static final Pattern ROOT_NAME = Pattern.compile(
        "rootProject\\.name\\s*=\\s*([\"'][^\"'\\n]+[\"'])");
    private static final Pattern RENAME = Pattern.compile(
        "project\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)\\.name\\s*=\\s*[\"']([^\"']+)[\"']");
    private static final Pattern PROJECT_DIR = Pattern.compile(
        "project\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)\\.projectDir\\s*=\\s*(?:new\\s+)?(?:file|File)\\s*\\(\\s*"
            + "(?:(?:settingsDir|rootDir|rootProject\\.projectDir|settings\\.rootDir)\\s*,\\s*)?[\"']([^\"']+)[\"']");
    private static final Pattern CATALOG_FILE = Pattern.compile(
        "create\\s*\\(\\s*[\"']libs[\"']\\s*\\)[^}]*?from\\s*\\(?\\s*files\\s*\\(\\s*[\"']([^\"']+)[\"']",
        Pattern.DOTALL);
    private static final Pattern PLUGIN_ID = Pattern.compile(
        "(?<![\\w.])id\\s*\\(?\\s*[\"']([^\"']+)[\"']\\s*\\)?(?:\\s*version\\s*\\(?\\s*([^\\s)]+)\\s*\\)?)?");
    private static final Pattern PLUGIN_ALIAS = Pattern.compile(
        "(?<![\\w.])alias\\s*\\(?\\s*libs\\.plugins\\.([\\w.]+?)(?:\\.get\\(\\))?\\s*\\)?(?=\\s|$|\\))");
    private static final Pattern APPLY_PLUGIN = Pattern.compile(
        "apply\\s*\\(?\\s*plugin\\s*[:=]\\s*[\"']([^\"']+)[\"']");
    private static final Pattern BOOT_CLASSPATH = Pattern.compile(
        "[\"']org\\.springframework\\.boot:spring-boot-gradle-plugin:([^\"']+)[\"']");
    private static final Pattern ASSIGNMENT = Pattern.compile(
        "(?m)^\\s*(?:(?:ext|extra|project\\.ext)\\.|def\\s+|val\\s+|var\\s+|String\\s+)?(\\w+)\\s*=\\s*"
            + "(.+?)\\s*;?\\s*$");
    private static final Pattern INDEXED_ASSIGNMENT = Pattern.compile(
        "(?m)(?:ext|extra)\\s*\\[\\s*[\"']([^\"']+)[\"']\\s*]\\s*=\\s*(.+?)\\s*$");
    private static final Pattern SET_ASSIGNMENT = Pattern.compile(
        "(?m)(?:ext|extra)\\.set\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*,\\s*(.+?)\\s*\\)\\s*$");
    private static final Pattern GROUP_OR_VERSION = Pattern.compile(
        "(?m)^\\s*(?:project\\.)?(group|version)\\b\\s*(?:=\\s*)?([\"'].*|\\S.*?)\\s*;?\\s*$");
    private static final Pattern RELEASE = Pattern.compile(
        "options\\.release(?:\\.set\\s*\\(|\\s*=\\s*)\\s*([^\\s)]+)");
    private static final Pattern SOURCE_COMPATIBILITY = Pattern.compile(
        "(?<![\\w.])(?:java\\.)?sourceCompatibility(?:\\.set\\s*\\(|\\s*=\\s*|\\s+)\\s*([^\\s)]+)");
    private static final Pattern TOOLCHAIN = Pattern.compile(
        "(?:languageVersion(?:\\.set\\s*\\(|\\s*=\\s*)\\s*JavaLanguageVersion\\.of|jvmToolchain)\\s*\\(\\s*([^\\s)]+)");
    private static final Pattern ENCODING = Pattern.compile(
        "options\\.encoding(?:\\.set\\s*\\(|\\s*=\\s*)\\s*([\"'][^\"']+[\"'])");
    private static final Pattern MAVEN_BOM = Pattern.compile("mavenBom\\s*\\(?\\s*([^\\s)]+)");
    private static final Pattern MAVEN_BLOCK = Pattern.compile(
        "maven\\s*\\{[^{}]*?\\burl\\s*(?:=\\s*)?(?:uri\\s*\\(\\s*)?[\"']([^\"'$]+)[\"']", Pattern.DOTALL);
    private static final Pattern MAVEN_CALL = Pattern.compile(
        "maven\\s*\\(\\s*(?:url\\s*=\\s*)?(?:uri\\s*\\(\\s*)?[\"']([^\"'$]+)[\"']");
    private static final Pattern MAP_ENTRY = Pattern.compile("^(\\w+)\\s*[:=]\\s*(.+)$", Pattern.DOTALL);
    private static final Pattern INTERPOLATION = Pattern.compile("\\$\\{([^}]+)}|\\$(\\w+)");
    private static final Pattern PROPERTY_CALL = Pattern.compile(
        "(?:project\\.|rootProject\\.)?(?:findProperty|property|providers\\.gradleProperty|System\\.getProperty)"
            + "\\s*\\(\\s*[\"']([^\"']+)[\"']\\s*\\)(?:\\.get\\(\\)|\\.orNull|\\.getOrNull\\(\\))?"
            + "(?:\\s+as\\s+String)?");
    private static final Pattern PROPERTY_INDEX = Pattern.compile(
        "(?:project\\.|rootProject\\.)?(?:ext|extra|properties)\\s*\\[\\s*[\"']([^\"']+)[\"']\\s*]"
            + "(?:\\s+as\\s+String)?");
    private static final Pattern PROPERTY_NAME = Pattern.compile(
        "(?:project\\.|rootProject\\.)?(?:ext\\.|extra\\.)?([A-Za-z_]\\w*)");
    private static final Pattern JAVA_VERSION = Pattern.compile(
        "JavaVersion\\.(?:VERSION_(\\d+(?:_\\d+)?)|toVersion\\s*\\(\\s*(.+?)\\s*\\))");
    private static final Pattern INVALID_PART = Pattern.compile("[^A-Za-z0-9_.-]");

    private final RepositorySystem system;
    private final RepositorySystemSession session;
    private final List<RemoteRepository> remotes;
    private final ModelBuilder modelBuilder = new DefaultModelBuilderFactory().newInstance();

    /**
     * Creates the reader for one MIMA context.
     *
     * @param system  repository system
     * @param session session with the settings of the user
     * @param remotes remote repositories of the settings
     */
    GradleProjectStructureReader(final RepositorySystem system, final RepositorySystemSession session,
            final List<RemoteRepository> remotes) {
        this.system = system;
        this.session = session;
        this.remotes = List.copyOf(remotes);
    }

    /**
     * Tells whether a folder holds a Gradle build or a project of one: a build or settings script lies in it.
     *
     * @param directory the folder
     * @return {@code true} for a Gradle build
     */
    static boolean isGradleProject(final Path directory) {
        return BUILD_FILES.stream().anyMatch(file -> Files.isRegularFile(directory.resolve(file)))
            || SETTINGS_FILES.stream().anyMatch(file -> Files.isRegularFile(directory.resolve(file)));
    }

    /**
     * Reads the projects in a folder and resolves their dependencies outside the folder.
     *
     * @param directory folder of the build or of a project inside a build; absolute and normalised
     * @return modules and class path
     * @throws DddlensException with {@link DddlensException#INVALID_PROJECT} if a script cannot be read
     */
    ProjectStructure read(final Path directory) {
        try {
            final Build build = build(directory);
            final Map<String, Script> scripts = new HashMap<>();
            final List<GradleProject> inside = build.projects().values().stream()
                .filter(project -> project.directory().startsWith(directory)).toList();
            final List<ProjectModule> modules = new ArrayList<>();
            final Set<String> reactor = new LinkedHashSet<>();
            for (final GradleProject project : inside) {
                final Script script = script(build, project, scripts);
                final ProjectModule module = module(project, script);
                modules.add(module);
                reactor.add(module.coordinate().key());
            }
            final Collected collected = new Collected();
            final Set<String> visited = new LinkedHashSet<>();
            inside.forEach(project -> visited.add(project.path()));
            for (final GradleProject project : inside) {
                collect(build, project, false, directory, scripts, visited, collected);
            }
            final List<RemoteRepository> repositories = new ArrayList<>(remotes);
            int number = 0;
            for (final String url : collected.repositories) {
                final String id = "gradle-" + ++number;
                if (repositories.stream().noneMatch(known -> known.getUrl().equals(url))) {
                    repositories.add(new RemoteRepository.Builder(id, "default", url).build());
                }
            }
            return structure(directory, modules, reactor, collected, repositories);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_PROJECT,
                "cannot read the Gradle build of " + directory + ": " + e.getMessage(), e);
        }
    }

    private ProjectStructure structure(final Path directory, final List<ProjectModule> modules,
            final Set<String> reactor, final Collected collected, final List<RemoteRepository> repositories) {
        final List<String> unresolved = new ArrayList<>(collected.unresolved);
        final Map<String, Dependency> managed = new LinkedHashMap<>();
        for (final Coordinates bom : collected.boms) {
            managed(bom, repositories, unresolved).forEach(dependency -> managed.putIfAbsent(
                key(dependency.getArtifact().getGroupId(), dependency.getArtifact().getArtifactId()), dependency));
        }
        for (final Coordinates constraint : collected.constraints) {
            if (constraint.version() != null) {
                managed.putIfAbsent(key(constraint.group(), constraint.artifact()), dependency(constraint,
                    constraint.version()));
            }
        }
        final List<Dependency> direct = new ArrayList<>();
        final Set<String> added = new LinkedHashSet<>();
        for (final Coordinates coordinates : collected.dependencies) {
            final String key = key(coordinates.group(), coordinates.artifact());
            if (reactor.contains(key) || !added.add(key + ":" + coordinates.classifier() + ":"
                + coordinates.extension())) {
                continue;
            }
            String version = coordinates.version();
            if (version == null && managed.containsKey(key)) {
                version = managed.get(key).getArtifact().getVersion();
            }
            if (version == null) {
                unresolved.add(key + " (no version in the Gradle build)");
                continue;
            }
            direct.add(dependency(coordinates, version));
        }
        final ProjectDependencies resolved = ProjectDependencies.resolve(system, session, repositories, direct,
            List.copyOf(managed.values()), unresolved);
        return new ProjectStructure(directory, modules, resolved.files(), resolved.unresolved());
    }

    /** The dependencies of a project, and with outside projects those they bring along. */
    private void collect(final Build build, final GradleProject project, final boolean consumed,
            final Path directory, final Map<String, Script> scripts, final Set<String> visited,
            final Collected collected) {
        final Script script = script(build, project, scripts);
        collected.repositories.addAll(script.repositories());
        collected.boms.addAll(script.boms());
        collected.constraints.addAll(script.constraints());
        collected.unresolved.addAll(script.unresolved());
        for (final Declaration declaration : script.declarations()) {
            if (consumed && !TRANSITIVE.contains(declaration.configuration())) {
                continue;
            }
            if (declaration.project() == null) {
                (declaration.platform() ? collected.boms : collected.dependencies).add(declaration.coordinates());
                continue;
            }
            final GradleProject target = build.projects().get(declaration.project());
            if (target == null) {
                collected.unresolved.add("project(\"" + declaration.project() + "\") (no project of the Gradle build)");
            } else if (!target.directory().startsWith(directory) && visited.add(target.path())) {
                final Script other = script(build, target, scripts);
                if (other.version() == null) {
                    collected.unresolved.add(other.group() + ":" + target.name() + " (Gradle project "
                        + target.path() + " outside the analysed folder without a known version)");
                } else {
                    collected.dependencies.add(new Coordinates(other.group(), target.name(), other.version(), null,
                        null));
                }
                collect(build, target, true, directory, scripts, visited, collected);
            }
        }
    }

    /** The managed dependencies of a BOM from its effective model. */
    private List<Dependency> managed(final Coordinates bom, final List<RemoteRepository> repositories,
            final List<String> unresolved) {
        if (bom.version() == null) {
            unresolved.add(key(bom.group(), bom.artifact()) + " (platform without version)");
            return List.of();
        }
        final ProjectModelResolver resolver = new ProjectModelResolver(system, session, repositories);
        try {
            final FileModelSource source = (FileModelSource) resolver.resolveModel(bom.group(), bom.artifact(),
                bom.version());
            final DefaultModelBuildingRequest request = new DefaultModelBuildingRequest();
            request.setModelSource(source);
            request.setValidationLevel(ModelBuildingRequest.VALIDATION_LEVEL_MINIMAL);
            request.setProcessPlugins(false);
            request.setTwoPhaseBuilding(false);
            request.setLocationTracking(false);
            final Properties properties = new Properties();
            properties.putAll(System.getProperties());
            request.setSystemProperties(properties);
            request.setModelResolver(resolver);
            final Model model = modelBuilder.build(request).getEffectiveModel();
            if (model.getDependencyManagement() == null) {
                return List.of();
            }
            return model.getDependencyManagement().getDependencies().stream()
                .filter(managed -> managed.getVersion() != null)
                .map(managed -> new Dependency(new DefaultArtifact(managed.getGroupId(), managed.getArtifactId(),
                    managed.getClassifier(), "jar", managed.getVersion()), "compile"))
                .toList();
        } catch (final UnresolvableModelException | ModelBuildingException | RuntimeException e) {
            unresolved.add(key(bom.group(), bom.artifact()) + ":pom:" + bom.version() + " (platform: "
                + MimaContexts.rootMessage(e) + ")");
            return List.of();
        }
    }

    private static ProjectModule module(final GradleProject project, final Script script) {
        final Path folder = project.directory();
        final List<Path> sources = existing(folder.resolve("src/main/java"));
        final List<Path> resources = existing(folder.resolve("src/main/resources"));
        final String group = part(script.group());
        final ArtifactCoordinate coordinate = new ArtifactCoordinate(group, part(project.name()),
            script.version() == null ? UNSPECIFIED : script.version().replaceAll("[^A-Za-z0-9_.+-]", "-"));
        return new ProjectModule(coordinate, folder, sources, resources, folder.resolve("build/classes/java/main"),
            script.release(), script.encoding(), sources.isEmpty() && project.buildFile() == null ? "pom" : "jar");
    }

    private static List<Path> existing(final Path folder) {
        return Files.isDirectory(folder) ? List.of(folder) : List.of();
    }

    private static String part(final String text) {
        final String part = INVALID_PART.matcher(text == null ? "" : text).replaceAll("-");
        return part.isEmpty() ? "unnamed" : part;
    }

    private static Dependency dependency(final Coordinates coordinates, final String version) {
        return new Dependency(new DefaultArtifact(coordinates.group(), coordinates.artifact(),
            coordinates.classifier(), coordinates.extension() == null ? "jar" : coordinates.extension(), version),
            "compile");
    }

    private static String key(final String group, final String artifact) {
        return group + ":" + artifact;
    }

    // ---------------------------------------------------------------------------------------------- settings

    /** Finds the build of a folder: the nearest settings script above that knows the folder, or the folder alone. */
    private static Build build(final Path directory) throws IOException {
        for (Path folder = directory; folder != null; folder = folder.getParent()) {
            final Optional<Path> settings = first(folder, SETTINGS_FILES);
            if (settings.isEmpty()) {
                continue;
            }
            final Build build = settings(folder, settings.get());
            final boolean known = folder.equals(directory) || build.projects().values().stream()
                .anyMatch(project -> project.directory().startsWith(directory)
                    || directory.startsWith(project.directory()) && !project.path().equals(":"));
            if (known) {
                return build;
            }
            break;
        }
        final Map<String, GradleProject> projects = new LinkedHashMap<>();
        projects.put(":", new GradleProject(":", fileName(directory), directory,
            first(directory, BUILD_FILES).orElse(null)));
        return new Build(directory, "", projects, properties(directory),
            GradleVersionCatalog.read(directory.resolve("gradle/libs.versions.toml")));
    }

    private static Build settings(final Path root, final Path file) throws IOException {
        final String text = GradleScripts.withoutComments(text(file));
        final Map<String, String> names = new LinkedHashMap<>();
        final Map<String, Path> folders = new HashMap<>();
        final Matcher rootName = ROOT_NAME.matcher(text);
        names.put(":", rootName.find() ? GradleScripts.unquote(rootName.group(1)) : fileName(root));
        final Matcher include = INCLUDE.matcher(text);
        while (include.find()) {
            for (final String literal : GradleScripts.literals(GradleScripts.argument(text, include.end()))) {
                final String path = normalise(literal);
                // the projects above a nested project exist too, they come first
                int colon = path.indexOf(':', 1);
                while (colon > 0) {
                    final String parent = path.substring(0, colon);
                    names.putIfAbsent(parent, parent.substring(parent.lastIndexOf(':') + 1));
                    colon = path.indexOf(':', colon + 1);
                }
                names.putIfAbsent(path, path.substring(path.lastIndexOf(':') + 1));
            }
        }
        final Matcher rename = RENAME.matcher(text);
        while (rename.find()) {
            names.computeIfPresent(normalise(rename.group(1)), (path, name) -> rename.group(2));
        }
        final Matcher folder = PROJECT_DIR.matcher(text);
        while (folder.find()) {
            folders.put(normalise(folder.group(1)), root.resolve(folder.group(2)).normalize());
        }
        final Map<String, GradleProject> projects = new LinkedHashMap<>();
        // a renamed project keeps its folder, but its path ends with the new name, as do the paths below it
        final Map<String, String> renamed = new HashMap<>();
        for (final String path : names.keySet()) {
            renamed.put(path, renamed(path, names));
        }
        for (final String path : names.keySet()) {
            final Path directory = folder(path, root, folders, renamed);
            projects.put(renamed.get(path), new GradleProject(renamed.get(path), names.get(path), directory,
                first(directory, BUILD_FILES).orElse(null)));
        }
        final Matcher catalog = CATALOG_FILE.matcher(text);
        final Path catalogFile = catalog.find() ? root.resolve(catalog.group(1)).normalize()
            : root.resolve("gradle/libs.versions.toml");
        return new Build(root, text, projects, properties(root), GradleVersionCatalog.read(catalogFile));
    }

    /** The folder of a project by its path as included: set in the settings, or the path below the root. */
    private static Path folder(final String path, final Path root, final Map<String, Path> folders,
            final Map<String, String> renamed) {
        final Path set = folders.containsKey(path) ? folders.get(path) : folders.get(renamed.get(path));
        if (set != null) {
            return set;
        }
        if (":".equals(path)) {
            return root;
        }
        final int colon = path.lastIndexOf(':');
        return folder(parent(path), root, folders, renamed).resolve(path.substring(colon + 1)).normalize();
    }

    /** The path of a project after renaming it and the projects above it. */
    private static String renamed(final String path, final Map<String, String> names) {
        if (":".equals(path)) {
            return path;
        }
        final String parent = renamed(parent(path), names);
        return (":".equals(parent) ? "" : parent) + ":" + names.getOrDefault(path, path.substring(
            path.lastIndexOf(':') + 1));
    }

    private static String parent(final String path) {
        final int colon = path.lastIndexOf(':');
        return colon <= 0 ? ":" : path.substring(0, colon);
    }

    private static String normalise(final String path) {
        return path.startsWith(":") ? path : ":" + path;
    }

    // ------------------------------------------------------------------------------------------------ scripts

    /** The facts of a project from its own script and the shared parts of the root script. */
    private Script script(final Build build, final GradleProject project, final Map<String, Script> scripts) {
        final Script known = scripts.get(project.path());
        if (known != null) {
            return known;
        }
        final GradleProject rootProject = build.projects().get(":");
        final String rootText = rootProject == null || rootProject.buildFile() == null ? ""
            : GradleScripts.withoutComments(readQuietly(rootProject.buildFile()));
        final String ownText = project.buildFile() == null ? ""
            : GradleScripts.withoutComments(readQuietly(project.buildFile()));
        final boolean root = ":".equals(project.path());
        final List<String> parts = new ArrayList<>();
        parts.add(GradleScripts.body(rootText, "allprojects"));
        if (!root) {
            parts.add(GradleScripts.body(rootText, "subprojects"));
        }
        parts.add(GradleScripts.without(root ? rootText : ownText, Set.of("buildscript", "allprojects",
            "subprojects")));

        final Map<String, String> properties = new HashMap<>(build.properties());
        if (!root) {
            assignments(GradleScripts.without(rootText, Set.of("buildscript", "allprojects", "subprojects")),
                build.catalog(), properties);
            properties.putAll(properties(project.directory()));
        }
        String group = properties.get("group");
        String version = properties.get("version");
        String release = null;
        String encoding = null;
        final Set<String> plugins = new LinkedHashSet<>();
        final Map<String, String> pluginVersions = pluginVersions(build, rootText);
        final List<Declaration> declarations = new ArrayList<>();
        final List<Coordinates> boms = new ArrayList<>();
        final List<Coordinates> constraints = new ArrayList<>();
        final List<String> unresolved = new ArrayList<>();
        final Set<String> repositories = new LinkedHashSet<>(repositories(build.settings()));
        boolean bootBom = false;
        for (final String part : parts) {
            assignments(part, build.catalog(), properties);
            final Matcher assignment = GROUP_OR_VERSION.matcher(GradleScripts.topLevel(part));
            while (assignment.find()) {
                final String value = evaluate(assignment.group(2), properties, build.catalog());
                if ("group".equals(assignment.group(1))) {
                    group = value == null ? group : value;
                } else {
                    version = value == null ? version : value;
                }
            }
            release = first(level(part, RELEASE, properties, build.catalog()),
                level(part, SOURCE_COMPATIBILITY, properties, build.catalog()),
                level(part, TOOLCHAIN, properties, build.catalog()), release);
            final Matcher charset = ENCODING.matcher(part);
            if (charset.find()) {
                encoding = evaluate(charset.group(1), properties, build.catalog());
            }
            plugins(part, build.catalog(), plugins, pluginVersions);
            repositories.addAll(repositories(part));
            for (final Block block : GradleScripts.blocks(part)) {
                if ("dependencies".equals(block.name())) {
                    bootBom |= dependencies(block.body(), build, properties, declarations, constraints, unresolved);
                } else if ("dependencyManagement".equals(block.name())) {
                    final Matcher bom = MAVEN_BOM.matcher(block.body());
                    while (bom.find()) {
                        if (bom.group(1).endsWith("BOM_COORDINATES")) {
                            bootBom = true;
                        } else {
                            coordinates(evaluate(bom.group(1), properties, build.catalog())).ifPresent(boms::add);
                        }
                    }
                }
            }
        }
        if (bootBom || plugins.contains(DEPENDENCY_MANAGEMENT_PLUGIN) && plugins.contains(BOOT_PLUGIN)) {
            final String boot = pluginVersions.get(BOOT_PLUGIN);
            if (boot == null) {
                unresolved.add(BOOT_BOM + " (version of the Spring Boot plugin unknown)");
            } else {
                boms.add(new Coordinates("org.springframework.boot", "spring-boot-dependencies", boot, null, null));
            }
        }
        if (group == null || group.isBlank()) {
            group = defaultGroup(build, project);
        }
        final Script script = new Script(group, version == null || version.isBlank()
            || UNSPECIFIED.equals(version) ? null : version, release, encoding, declarations, boms, constraints,
            List.copyOf(repositories), unresolved);
        scripts.put(project.path(), script);
        return script;
    }

    /** Gradle's default group: the path of the parent project, led by the name of the root project. */
    private static String defaultGroup(final Build build, final GradleProject project) {
        if (":".equals(project.path())) {
            return build.projects().get(":").name();
        }
        final String parent = project.path().substring(0, project.path().lastIndexOf(':'));
        final StringBuilder group = new StringBuilder(build.projects().get(":").name());
        if (!parent.isEmpty()) {
            group.append(parent.replace(':', '.'));
        }
        return group.toString();
    }

    /** Reads a dependencies block; tells whether it names the BOM of the Spring Boot plugin. */
    private boolean dependencies(final String body, final Build build, final Map<String, String> properties,
            final List<Declaration> declarations, final List<Coordinates> constraints,
            final List<String> unresolved) {
        boolean bootBom = false;
        for (final Block block : GradleScripts.blocks(body)) {
            if ("constraints".equals(block.name())) {
                final String text = GradleScripts.topLevel(block.body());
                final Matcher constraint = CONSTRAINT.matcher(text);
                while (constraint.find()) {
                    for (final Declaration declared : notation(constraint.group(1),
                        GradleScripts.argument(text, constraint.end()), build, properties, unresolved)) {
                        if (declared.coordinates() != null) {
                            constraints.add(declared.coordinates());
                        }
                    }
                }
            }
        }
        final String text = GradleScripts.topLevel(body);
        final Matcher declaration = DECLARATION.matcher(text);
        while (declaration.find()) {
            final String argument = GradleScripts.argument(text, declaration.end());
            if (argument.contains("BOM_COORDINATES")) {
                bootBom = true;
                continue;
            }
            declarations.addAll(notation(declaration.group(1), argument, build, properties, unresolved));
        }
        return bootBom;
    }

    /** The dependencies of one declaration: coordinates, a map, catalog entries, a platform or a project. */
    private List<Declaration> notation(final String configuration, final String argument, final Build build,
            final Map<String, String> properties, final List<String> unresolved) {
        String text = argument.strip().replaceAll("\\{\\s*}$", "").strip();
        boolean platform = false;
        final Matcher wrapped = Pattern.compile("^(platform|enforcedPlatform)\\s*\\((.*)\\)$", Pattern.DOTALL)
            .matcher(text);
        if (wrapped.matches()) {
            platform = true;
            text = wrapped.group(2).strip();
        }
        if (text.startsWith("(") && text.endsWith(")")) {
            text = text.substring(1, text.length() - 1).strip();
        }
        final List<Declaration> declarations = new ArrayList<>();
        if (text.startsWith("project(") || text.startsWith("project (")) {
            final List<String> literals = GradleScripts.literals(text);
            if (!literals.isEmpty()) {
                declarations.add(new Declaration(configuration, null, normalise(literals.getFirst()), false));
            }
            return declarations;
        }
        if (text.startsWith("projects.")) {
            final String accessor = text.substring("projects.".length()).replace(".dependencyProject", "");
            final String named = text;
            build.projects().values().stream().filter(project -> accessor(project.path()).equals(accessor))
                .findFirst().ifPresentOrElse(project -> declarations.add(new Declaration(configuration, null,
                    project.path(), false)), () -> unresolved.add(named + " (no project of the Gradle build)"));
            return declarations;
        }
        if (text.startsWith("libs.")) {
            final String accessor = text.substring("libs.".length()).replaceAll("\\.get\\(\\)$", "");
            final List<Library> libraries = accessor.startsWith("bundles.")
                ? build.catalog().bundle(accessor.substring("bundles.".length()))
                : build.catalog().library(accessor).map(List::of).orElse(List.of());
            if (libraries.isEmpty()) {
                unresolved.add(text + " (not in the version catalog)");
            }
            for (final Library library : libraries) {
                declarations.add(new Declaration(configuration, new Coordinates(library.group(), library.name(),
                    library.version(), null, null), null, platform));
            }
            return declarations;
        }
        final List<String> parts = GradleScripts.splitTopLevel(text);
        if (parts.stream().anyMatch(part -> part.matches("(?s)name\\s*[:=].*"))) {
            final Map<String, String> map = new HashMap<>();
            for (final String part : parts) {
                final Matcher entry = MAP_ENTRY.matcher(part);
                if (entry.matches()) {
                    map.put(entry.group(1), evaluate(entry.group(2), properties, build.catalog()));
                }
            }
            if (map.get("group") != null && map.get("name") != null) {
                declarations.add(new Declaration(configuration, new Coordinates(map.get("group"), map.get("name"),
                    map.get("version"), map.get("classifier"), map.get("ext")), null, platform));
            } else {
                unresolved.add(text + " (dependency not readable from the Gradle build)");
            }
            return declarations;
        }
        for (final String part : parts) {
            if (part.startsWith("files(") || part.startsWith("fileTree(") || part.startsWith("kotlin(")
                || part.startsWith("gradleApi(") || part.startsWith("localGroovy(")) {
                continue;
            }
            final Optional<Coordinates> coordinates = coordinates(evaluate(part, properties, build.catalog()));
            if (coordinates.isPresent()) {
                declarations.add(new Declaration(configuration, coordinates.get(), null, platform));
            } else {
                unresolved.add(part + " (dependency not readable from the Gradle build)");
            }
        }
        return declarations;
    }

    /** The accessor of a project path for type-safe project accessors, e.g. {@code :my-app} to {@code myApp}. */
    private static String accessor(final String path) {
        final List<String> segments = new ArrayList<>();
        for (final String segment : path.substring(1).split(":")) {
            final StringBuilder camel = new StringBuilder();
            boolean upper = false;
            for (final char c : segment.toCharArray()) {
                if (c == '-' || c == '_') {
                    upper = true;
                } else {
                    camel.append(upper ? Character.toUpperCase(c) : c);
                    upper = false;
                }
            }
            segments.add(camel.toString());
        }
        return String.join(".", segments);
    }

    /** Coordinates {@code group:artifact[:version[:classifier]][@extension]}. */
    private static Optional<Coordinates> coordinates(final String notation) {
        if (notation == null || notation.isBlank()) {
            return Optional.empty();
        }
        String text = notation.strip();
        String extension = null;
        final int at = text.indexOf('@');
        if (at > 0) {
            extension = text.substring(at + 1);
            text = text.substring(0, at);
        }
        final String[] parts = text.split(":");
        if (parts.length < 2 || parts.length > 4 || parts[0].isBlank() || parts[1].isBlank()
            || INVALID_PART.matcher(parts[0] + parts[1]).find()) {
            return Optional.empty();
        }
        return Optional.of(new Coordinates(parts[0], parts[1], parts.length > 2 && !parts[2].isBlank() ? parts[2]
            : null, parts.length > 3 ? parts[3] : null, extension));
    }

    /** Collects the plugins a part applies and the versions it declares. */
    private static void plugins(final String part, final GradleVersionCatalog catalog, final Set<String> plugins,
            final Map<String, String> versions) {
        final String block = GradleScripts.body(part, "plugins");
        final Matcher id = PLUGIN_ID.matcher(block);
        while (id.find()) {
            plugins.add(id.group(1));
            if (id.group(2) != null) {
                Optional.ofNullable(evaluate(id.group(2), Map.of(), catalog))
                    .ifPresent(version -> versions.put(id.group(1), version));
            }
        }
        final Matcher alias = PLUGIN_ALIAS.matcher(block);
        while (alias.find()) {
            catalog.plugin(alias.group(1)).ifPresent(plugin -> {
                plugins.add(plugin.id());
                if (plugin.version() != null) {
                    versions.put(plugin.id(), plugin.version());
                }
            });
        }
        final Matcher applied = APPLY_PLUGIN.matcher(part);
        while (applied.find()) {
            plugins.add(applied.group(1));
        }
    }

    /** Versions of plugins the settings, the root script and the catalog declare for the whole build. */
    private static Map<String, String> pluginVersions(final Build build, final String rootText) {
        final Map<String, String> versions = new HashMap<>();
        build.catalog().plugins().stream().filter(plugin -> plugin.version() != null)
            .forEach(plugin -> versions.put(plugin.id(), plugin.version()));
        for (final String text : List.of(build.settings(), rootText)) {
            plugins(GradleScripts.body(text, "pluginManagement"), build.catalog(), new LinkedHashSet<>(), versions);
            plugins(text, build.catalog(), new LinkedHashSet<>(), versions);
            final Matcher classpath = BOOT_CLASSPATH.matcher(text);
            if (classpath.find()) {
                Optional.ofNullable(evaluate("\"" + classpath.group(1) + "\"", build.properties(), build.catalog()))
                    .ifPresent(version -> versions.putIfAbsent(BOOT_PLUGIN, version));
            }
        }
        return versions;
    }

    /** Addresses of Maven repositories a text declares; the local repository and Gradle's portal are left out. */
    private static List<String> repositories(final String text) {
        final List<String> urls = new ArrayList<>();
        for (final Pattern pattern : List.of(MAVEN_BLOCK, MAVEN_CALL)) {
            final Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                if (matcher.group(1).startsWith("http")) {
                    urls.add(matcher.group(1));
                }
            }
        }
        if (text.contains("google()")) {
            urls.add("https://dl.google.com/dl/android/maven2/");
        }
        return urls;
    }

    /** Variables of a part: {@code ext}, {@code extra} and local variables with a value that can be read. */
    private static void assignments(final String part, final GradleVersionCatalog catalog,
            final Map<String, String> properties) {
        final String text = GradleScripts.topLevel(part) + "\n" + GradleScripts.body(part, "ext");
        for (final Pattern pattern : List.of(ASSIGNMENT, INDEXED_ASSIGNMENT, SET_ASSIGNMENT)) {
            final Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                final String name = matcher.group(1);
                if ("group".equals(name) || "version".equals(name)) {
                    continue;
                }
                final String value = evaluate(matcher.group(2), properties, catalog);
                if (value != null) {
                    properties.put(name, value);
                }
            }
        }
    }

    /** The language level a pattern finds in a part, or {@code null}. */
    private static String level(final String part, final Pattern pattern, final Map<String, String> properties,
            final GradleVersionCatalog catalog) {
        final Matcher matcher = pattern.matcher(part);
        String level = null;
        while (matcher.find()) {
            final String value = javaVersion(matcher.group(1), properties, catalog);
            level = value == null ? level : value;
        }
        return level;
    }

    private static String javaVersion(final String expression, final Map<String, String> properties,
            final GradleVersionCatalog catalog) {
        final Matcher constant = JAVA_VERSION.matcher(expression);
        String value;
        if (constant.lookingAt()) {
            value = constant.group(1) != null ? constant.group(1).replace('_', '.')
                : evaluate(constant.group(2), properties, catalog);
        } else {
            value = evaluate(expression, properties, catalog);
        }
        if (value == null) {
            return null;
        }
        value = value.strip();
        if (value.startsWith("1.") && value.length() > 2) {
            value = value.substring(2);
        }
        return value.matches("\\d+") ? value : null;
    }

    @SafeVarargs
    private static <T> T first(final T... values) {
        for (final T value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------- expressions

    /**
     * The value of a simple expression: a string literal with interpolations, a number, a property, an entry of the
     * catalog's versions, or one of several alternatives with {@code ?:}.
     *
     * @param expression the text of the expression
     * @param properties known properties and variables
     * @param catalog    version catalog
     * @return the value, or {@code null} if it cannot be read from the text
     */
    static String evaluate(final String expression, final Map<String, String> properties,
            final GradleVersionCatalog catalog) {
        if (expression == null) {
            return null;
        }
        String text = expression.strip().replaceAll(";$", "").strip();
        if (text.isEmpty()) {
            return null;
        }
        if (text.contains("?:")) {
            for (final String alternative : text.split("\\?:")) {
                final String value = evaluate(alternative, properties, catalog);
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
            return null;
        }
        text = text.replaceAll("\\.get\\(\\)$", "").replaceAll("\\s+as\\s+String$", "").strip();
        if ((text.startsWith("\"") || text.startsWith("'")) && GradleScripts.endOfString(text, 0) == text.length()) {
            final String content = GradleScripts.unquote(text);
            return text.startsWith("\"") ? interpolate(content, properties, catalog) : content;
        }
        if (text.matches("\\d+(\\.\\d+)*")) {
            return text;
        }
        if (text.startsWith("libs.versions.")) {
            return catalog.version(text.substring("libs.versions.".length())).orElse(null);
        }
        for (final Pattern pattern : List.of(PROPERTY_CALL, PROPERTY_INDEX, PROPERTY_NAME)) {
            final Matcher matcher = pattern.matcher(text);
            if (matcher.matches()) {
                // system properties of the build come from gradle.properties with the prefix systemProp.
                return text.startsWith("System.") ? properties.get("systemProp." + matcher.group(1))
                    : properties.get(matcher.group(1));
            }
        }
        return null;
    }

    private static String interpolate(final String text, final Map<String, String> properties,
            final GradleVersionCatalog catalog) {
        final Matcher matcher = INTERPOLATION.matcher(text);
        final StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            final String value = matcher.group(1) != null ? evaluate(matcher.group(1), properties, catalog)
                : properties.get(matcher.group(2));
            if (value == null) {
                return null;
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    // ------------------------------------------------------------------------------------------------- files

    private static Map<String, String> properties(final Path folder) {
        final Path file = folder.resolve("gradle.properties");
        final Map<String, String> values = new HashMap<>();
        if (Files.isRegularFile(file)) {
            final Properties properties = new Properties();
            try (InputStream in = Files.newInputStream(file)) {
                properties.load(in);
            } catch (final IOException e) {
                throw new DddlensException(DddlensException.INVALID_PROJECT, "cannot read " + file + ": "
                    + e.getMessage(), e);
            }
            properties.stringPropertyNames().forEach(name -> values.put(name, properties.getProperty(name).strip()));
        }
        return values;
    }

    private static Optional<Path> first(final Path folder, final List<String> names) {
        return names.stream().map(folder::resolve).filter(Files::isRegularFile).findFirst();
    }

    private static String text(final Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String readQuietly(final Path file) {
        try {
            return text(file);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_PROJECT, "cannot read " + file + ": "
                + e.getMessage(), e);
        }
    }

    private static String fileName(final Path folder) {
        return folder.getFileName() == null ? "root" : folder.getFileName().toString();
    }

    // ------------------------------------------------------------------------------------------------- model

    /**
     * A Gradle build.
     *
     * @param root       folder of the settings script
     * @param settings   text of the settings script without comments; empty without settings
     * @param projects   projects by path, the root project {@code :} first
     * @param properties properties of {@code gradle.properties} in the root folder
     * @param catalog    version catalog {@code libs}
     */
    private record Build(Path root, String settings, Map<String, GradleProject> projects,
            Map<String, String> properties, GradleVersionCatalog catalog) {
    }

    /**
     * A project of a build.
     *
     * @param path      path, e.g. {@code :app}
     * @param name      name, the artifact
     * @param directory folder
     * @param buildFile build script, or {@code null}
     */
    private record GradleProject(String path, String name, Path directory, Path buildFile) {
    }

    /**
     * What the scripts tell of a project.
     *
     * @param group        group
     * @param version      version, or {@code null} if unknown
     * @param release      language level, or {@code null}
     * @param encoding     encoding of the sources, or {@code null}
     * @param declarations declared dependencies of the main sources
     * @param boms         platforms and BOMs
     * @param constraints  versions of constraints
     * @param repositories addresses of Maven repositories
     * @param unresolved   declarations that cannot be read
     */
    private record Script(String group, String version, String release, String encoding,
            List<Declaration> declarations, List<Coordinates> boms, List<Coordinates> constraints,
            List<String> repositories, List<String> unresolved) {
    }

    /**
     * One declared dependency: coordinates or another project.
     *
     * @param configuration configuration, e.g. {@code api}
     * @param coordinates   coordinates, or {@code null} for a project
     * @param project       path of a project, or {@code null}
     * @param platform      declared as platform
     */
    private record Declaration(String configuration, Coordinates coordinates, String project, boolean platform) {
    }

    /**
     * Coordinates of a dependency.
     *
     * @param group      group
     * @param artifact   artifact
     * @param version    version, or {@code null} if a platform provides it
     * @param classifier classifier, or {@code null}
     * @param extension  extension, or {@code null} for {@code jar}
     */
    private record Coordinates(String group, String artifact, String version, String classifier, String extension) {
    }

    /** What the projects of the folder need, in order. */
    private static final class Collected {
        private final Set<Coordinates> dependencies = new LinkedHashSet<>();
        private final Set<Coordinates> boms = new LinkedHashSet<>();
        private final List<Coordinates> constraints = new ArrayList<>();
        private final Set<String> repositories = new LinkedHashSet<>();
        private final Set<String> unresolved = new LinkedHashSet<>();
    }
}
