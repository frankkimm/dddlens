package de.kimmlingen.dddlens.adapter.out.typescript;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.adapter.out.typescript.angular.AngularTechnology;
import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.workspace.HttpWrapper;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.FrontendLanguageExtension;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * The language TypeScript: reads the TypeScript files of a frontend project (without {@code node_modules}, tests and
 * declaration files) with the compiler in GraalJS and hands the facts to the technologies, Angular first.
 */
public final class TypeScriptLanguageExtension implements FrontendLanguageExtension {

    /** Identifier of the extension. */
    public static final String ID = "typescript";

    private static final List<String> SKIPPED = List.of("node_modules", "dist", ".angular", "target", "e2e");
    /** Packages of the frameworks and of the platform; their code is not needed to read the project. */
    private static final List<String> FRAMEWORKS = List.of("@angular/", "@ngrx/", "rxjs", "tslib", "zone.js",
        "@types/");
    /** Notes the generators of clients put at the top of the files they make. */
    private static final List<String> GENERATOR_NOTES = List.of("OpenAPI Generator", "openapi-generator",
        "ng-openapi-gen", "openapi-typescript-codegen", "Do not edit the class manually");
    private static final int HEAD = 2_000;
    private static final int PACKAGE_DEPTH = 4;
    private static final int PACKAGE_FILES = 50;

    private final AngularTechnology angular = new AngularTechnology();
    private TypeScriptParser parser;

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.LANGUAGE);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public Optional<FrontendApplication> read(final String name, final Path directory,
            final List<HttpWrapper> wrappers) {
        final Map<String, String> sources = sources(directory);
        if (sources.isEmpty()) {
            return Optional.empty();
        }
        final List<JsonNode> parsed = parser().parse(sources);
        final Set<String> generatedFiles = new TreeSet<>();
        sources.forEach((file, text) -> {
            if (generated(text)) {
                generatedFiles.add(file);
            }
        });
        final Set<String> generatedPackages = new TreeSet<>();
        final List<String> missingPackages = new ArrayList<>();
        for (final String module : new ProjectFacts(parsed).externalModules()) {
            final String pkg = packageOf(module);
            if (FRAMEWORKS.stream().anyMatch(pkg::startsWith) || generatedPackages.contains(pkg)
                || missingPackages.contains(pkg)) {
                continue;
            }
            final Path folder = directory.resolve("node_modules").resolve(pkg);
            if (!Files.isDirectory(folder)) {
                missingPackages.add(pkg);
            } else if (generatedPackage(folder)) {
                generatedPackages.add(pkg);
            }
        }
        final ProjectFacts facts = new ProjectFacts(parsed, generatedFiles, generatedPackages, missingPackages);
        if (!angular.recognises(facts)) {
            return Optional.empty();
        }
        return Optional.of(angular.read(name, directory, facts, wrappers));
    }

    /** Whether a source was made by a generator of clients, by the note the generators put at its top. */
    static boolean generated(final String text) {
        final String head = text.length() > HEAD ? text.substring(0, HEAD) : text;
        return GENERATOR_NOTES.stream().anyMatch(head::contains);
    }

    /** The package of a module, e.g. {@code @scope/name} of {@code @scope/name/sub}. */
    static String packageOf(final String module) {
        final String[] parts = module.split("/");
        return module.startsWith("@") && parts.length > 1 ? parts[0] + "/" + parts[1] : parts[0];
    }

    /** Whether a package holds generated clients: one of its first script files carries the note of a generator. */
    private static boolean generatedPackage(final Path folder) {
        try (Stream<Path> files = Files.walk(folder, PACKAGE_DEPTH)) {
            return files.filter(Files::isRegularFile).filter(file -> {
                final String fileName = file.getFileName().toString();
                return fileName.endsWith(".mjs") || fileName.endsWith(".js") || fileName.endsWith(".d.ts");
            }).sorted().limit(PACKAGE_FILES).anyMatch(file -> {
                try {
                    return generated(Files.readString(file, StandardCharsets.UTF_8));
                } catch (final IOException e) {
                    return false;
                }
            });
        } catch (final IOException e) {
            return false;
        }
    }

    private synchronized TypeScriptParser parser() {
        if (parser == null) {
            parser = new TypeScriptParser();
        }
        return parser;
    }

    /**
     * The TypeScript files of the project by path relative to it, sorted: those below the source folders the
     * projects of {@code angular.json} name ({@code sourceRoot}), all without such a name; documentation and end to
     * end tests beside the application are no part of it.
     */
    static Map<String, String> sources(final Path directory) {
        final Map<String, String> sources = new LinkedHashMap<>();
        if (!Files.isDirectory(directory)) {
            return sources;
        }
        final List<String> roots = sourceRoots(directory);
        try (Stream<Path> files = Files.walk(directory)) {
            for (final Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                final String relative = directory.relativize(file).toString().replace('\\', '/');
                final String fileName = file.getFileName().toString();
                if (!fileName.endsWith(".ts") || fileName.endsWith(".d.ts") || fileName.endsWith(".spec.ts")
                    || SKIPPED.stream().anyMatch(skipped -> relative.startsWith(skipped + "/")
                        || relative.contains("/" + skipped + "/"))
                    || !roots.isEmpty() && roots.stream().noneMatch(root -> relative.startsWith(root + "/"))) {
                    continue;
                }
                sources.put(relative, Files.readString(file, StandardCharsets.UTF_8));
            }
        } catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
        return sources;
    }

    /** The source folders of the projects in {@code angular.json}; empty without the file or without a name. */
    private static List<String> sourceRoots(final Path directory) {
        final Path file = directory.resolve("angular.json");
        if (!Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            final JsonNode angular = new ObjectMapper().readTree(file.toFile());
            final List<String> roots = new ArrayList<>();
            angular.path("projects").forEach(project -> {
                final String root = project.path("sourceRoot").asText("").replace('\\', '/').replaceAll("/+$", "");
                if (!root.isEmpty() && !roots.contains(root)) {
                    roots.add(root);
                }
            });
            return roots;
        } catch (final IOException | RuntimeException e) {
            return List.of();
        }
    }
}
