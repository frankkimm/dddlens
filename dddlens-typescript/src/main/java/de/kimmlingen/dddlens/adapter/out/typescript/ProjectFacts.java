package de.kimmlingen.dddlens.adapter.out.typescript;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The facts of all files of a project with what the technologies need across files: classes by name, constants and
 * functions per file, imports, the resolution of relative module paths and the evaluation of string expressions.
 */
public final class ProjectFacts {

    /** Placeholder for a part of an address that is only known at run time. */
    public static final String PLACEHOLDER = "{…}";

    private static final Set<String> ENCODERS = Set.of("encodeURIComponent", "encodeURI", "String", "enc");
    private static final int MAX_DEPTH = 6;

    private final Map<String, JsonNode> files = new LinkedHashMap<>();
    private final Map<String, ClassFacts> classes = new LinkedHashMap<>();

    /**
     * A class with the file it is declared in.
     *
     * @param file  path of the file relative to the project
     * @param facts the facts of the class
     */
    public record ClassFacts(String file, JsonNode facts) {

        /**
         * Returns the name of the class.
         *
         * @return the name
         */
        public String name() {
            return facts.path("name").asText();
        }

        /**
         * Finds a member.
         *
         * @param member name of the member
         * @return its facts, if the class has it
         */
        public Optional<JsonNode> member(final String member) {
            for (final JsonNode candidate : facts.path("members")) {
                if (member.equals(candidate.path("name").asText())) {
                    return Optional.of(candidate);
                }
            }
            return Optional.empty();
        }

        /**
         * Finds a decorator.
         *
         * @param decorator name of the decorator
         * @return its facts, if the class has it
         */
        public Optional<JsonNode> decorator(final String decorator) {
            for (final JsonNode candidate : facts.path("decorators")) {
                if (decorator.equals(candidate.path("n").asText())) {
                    return Optional.of(candidate);
                }
            }
            return Optional.empty();
        }
    }

    private final Set<String> generatedFiles;
    private final Set<String> generatedPackages;
    private final List<String> missingPackages;

    /**
     * Indexes the facts of a project without generated code and with all packages available.
     *
     * @param facts the facts per file as the parser returned them
     */
    public ProjectFacts(final List<JsonNode> facts) {
        this(facts, Set.of(), Set.of(), List.of());
    }

    /**
     * Indexes the facts.
     *
     * @param facts             the facts per file as the parser returned them
     * @param generatedFiles    files of the project made by a generator of clients, e.g. OpenAPI Generator
     * @param generatedPackages packages that hold clients made by such a generator
     * @param missingPackages   packages the project imports whose code is not available
     */
    public ProjectFacts(final List<JsonNode> facts, final Set<String> generatedFiles,
            final Set<String> generatedPackages, final List<String> missingPackages) {
        this.generatedFiles = Set.copyOf(generatedFiles);
        this.generatedPackages = Set.copyOf(generatedPackages);
        this.missingPackages = List.copyOf(missingPackages);
        for (final JsonNode file : facts) {
            final String name = file.path("file").asText();
            files.put(name, file);
            for (final JsonNode type : file.path("classes")) {
                if (type.path("name").isTextual()) {
                    classes.putIfAbsent(type.path("name").asText(), new ClassFacts(name, type));
                }
            }
        }
    }

    /**
     * Tells whether a file of the project was made by a generator of clients.
     *
     * @param file path relative to the project
     * @return {@code true} for generated code
     */
    public boolean generated(final String file) {
        return generatedFiles.contains(file);
    }

    /**
     * Tells whether a class named in a file is a generated client: declared in a generated file of the project or
     * imported from a package of generated clients.
     *
     * @param file the file that names the class
     * @param name the name used there
     * @return {@code true} for a generated client
     */
    public boolean generatedClient(final String file, final String name) {
        final JsonNode facts = files.get(file);
        if (facts != null) {
            for (final JsonNode imported : facts.path("imports")) {
                for (final JsonNode binding : imported.path("names")) {
                    if (name.equals(binding.path("alias").asText())) {
                        final String module = imported.path("from").asText();
                        if (!module.startsWith(".")) {
                            return generatedPackages.stream().anyMatch(module::startsWith);
                        }
                        return resolveModule(file, module).map(generatedFiles::contains).orElse(false);
                    }
                }
            }
        }
        final ClassFacts type = classes.get(name);
        return type != null && generatedFiles.contains(type.file());
    }

    /**
     * Returns the packages the project imports whose code is not available.
     *
     * @return the packages
     */
    public List<String> missingPackages() {
        return missingPackages;
    }

    /**
     * Returns the facts of the files.
     *
     * @return by path relative to the project
     */
    public Map<String, JsonNode> files() {
        return files;
    }

    /**
     * Returns the classes.
     *
     * @return by name; the first declaration wins
     */
    public Map<String, ClassFacts> classes() {
        return classes;
    }

    /**
     * Tells whether a file imports from a module, e.g. a framework.
     *
     * @param module the module or a prefix of it, e.g. {@code @angular/}
     * @return {@code true} if any file imports from it
     */
    public boolean imports(final String module) {
        for (final JsonNode file : files.values()) {
            for (final JsonNode imported : file.path("imports")) {
                if (imported.path("from").asText().startsWith(module)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The modules the project imports that are no files of it, e.g. packages.
     *
     * @return the modules in the order they occur
     */
    public List<String> externalModules() {
        final List<String> modules = new ArrayList<>();
        for (final JsonNode file : files.values()) {
            for (final JsonNode imported : file.path("imports")) {
                final String from = imported.path("from").asText();
                if (!from.startsWith(".") && !modules.contains(from)) {
                    modules.add(from);
                }
            }
        }
        return modules;
    }

    /**
     * Resolves the module path of an import relative to the importing file.
     *
     * @param file   the importing file
     * @param module the module path, e.g. {@code ./views/files}
     * @return the file of the project, if it is one
     */
    public Optional<String> resolveModule(final String file, final String module) {
        if (!module.startsWith(".")) {
            return Optional.empty();
        }
        final int slash = file.lastIndexOf('/');
        final List<String> parts = new ArrayList<>(List.of((slash < 0 ? "" : file.substring(0, slash)).split("/")));
        parts.removeIf(String::isEmpty);
        for (final String part : module.split("/")) {
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.removeLast();
                }
            } else if (!".".equals(part) && !part.isEmpty()) {
                parts.add(part);
            }
        }
        final String base = String.join("/", parts);
        for (final String candidate : List.of(base, base + ".ts", base + "/index.ts")) {
            if (files.containsKey(candidate)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * Finds a constant of a file, also one imported into it.
     *
     * @param file the file that names it
     * @param name the name used in the file
     * @return the expression it is initialised with
     */
    public Optional<JsonNode> constant(final String file, final String name) {
        final JsonNode facts = files.get(file);
        if (facts == null) {
            return Optional.empty();
        }
        for (final JsonNode constant : facts.path("consts")) {
            if (name.equals(constant.path("name").asText()) && !constant.path("e").isMissingNode()) {
                return Optional.of(constant.path("e"));
            }
        }
        for (final JsonNode imported : facts.path("imports")) {
            for (final JsonNode binding : imported.path("names")) {
                if (name.equals(binding.path("alias").asText())) {
                    final Optional<String> origin = resolveModule(file, imported.path("from").asText());
                    if (origin.isPresent() && !origin.get().equals(file)) {
                        return constant(origin.get(), binding.path("name").asText());
                    }
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Finds the file that declares a constant a file names, following its imports.
     *
     * @param file the file that names it
     * @param name the name used in the file
     * @return the file that declares it; the file itself if no import names it
     */
    private String declaringFile(final String file, final String name) {
        final JsonNode facts = files.get(file);
        if (facts == null) {
            return file;
        }
        for (final JsonNode constant : facts.path("consts")) {
            if (name.equals(constant.path("name").asText())) {
                return file;
            }
        }
        for (final JsonNode imported : facts.path("imports")) {
            for (final JsonNode binding : imported.path("names")) {
                if (name.equals(binding.path("alias").asText())) {
                    final Optional<String> origin = resolveModule(file, imported.path("from").asText());
                    if (origin.isPresent() && !origin.get().equals(file)) {
                        return declaringFile(origin.get(), binding.path("name").asText());
                    }
                }
            }
        }
        return file;
    }

    /**
     * Finds the file a name is imported from, or the file itself if it declares it.
     *
     * @param file the file that names it
     * @param name the name used in the file
     * @return the file of the project that declares it, with the name there
     */
    public Optional<Map.Entry<String, String>> origin(final String file, final String name) {
        final JsonNode facts = files.get(file);
        if (facts == null) {
            return Optional.empty();
        }
        for (final JsonNode imported : facts.path("imports")) {
            for (final JsonNode binding : imported.path("names")) {
                if (name.equals(binding.path("alias").asText())) {
                    return resolveModule(file, imported.path("from").asText())
                        .map(origin -> Map.entry(origin, binding.path("name").asText()));
                }
            }
        }
        return Optional.of(Map.entry(file, name));
    }

    /**
     * Where a string expression is evaluated: the file, the class for {@code this}, and values of parameters.
     *
     * @param file   the file
     * @param type   the class; {@code null} outside of a class
     * @param params values of parameters, {@code null} for unknown
     */
    public record Scope(String file, ClassFacts type, Map<String, String> params) {
    }

    /**
     * Evaluates an expression as a string: literals, template literals, concatenation, constants (also imported
     * ones, e.g. of an environment file), read-only fields with a constant value, properties of constant objects and
     * parameters. Parts only known at run time become {@link #PLACEHOLDER}.
     *
     * @param expression the expression
     * @param scope      where it is evaluated
     * @return the string; {@code null} if the expression is not a string at all or its start is unknown
     */
    public String evaluate(final JsonNode expression, final Scope scope) {
        return evaluate(expression, scope, 0);
    }

    private String evaluate(final JsonNode expression, final Scope scope, final int depth) {
        if (expression == null || expression.isNull() || expression.isMissingNode() || depth > MAX_DEPTH) {
            return null;
        }
        final String kind = expression.path("k").asText();
        switch (kind) {
            case "s", "n" -> {
                return expression.path("v").asText();
            }
            case "t" -> {
                final StringBuilder out = new StringBuilder(expression.path("h").asText());
                for (final JsonNode span : expression.path("s")) {
                    final String value = evaluate(span.path("e"), scope, depth + 1);
                    out.append(value == null ? PLACEHOLDER : value).append(span.path("l").asText());
                }
                return out.toString();
            }
            case "+" -> {
                final String left = evaluate(expression.path("l"), scope, depth + 1);
                final String right = evaluate(expression.path("r"), scope, depth + 1);
                return left == null ? null : left + (right == null ? PLACEHOLDER : right);
            }
            case "id" -> {
                final String name = expression.path("v").asText();
                if (scope.params() != null && scope.params().containsKey(name)) {
                    return scope.params().get(name);
                }
                // a constant is evaluated where it is declared: its value may name constants of that file
                final Scope declared = new Scope(declaringFile(scope.file(), name), null, Map.of());
                return constant(scope.file(), name).map(value -> evaluate(value, declared, depth + 1)).orElse(null);
            }
            case "p" -> {
                return property(expression, scope, depth);
            }
            case "c" -> {
                final JsonNode callee = expression.path("f");
                if ("id".equals(callee.path("k").asText()) && ENCODERS.contains(callee.path("v").asText())) {
                    return PLACEHOLDER;
                }
                return helper(expression, scope, depth);
            }
            default -> {
                return null;
            }
        }
    }

    /**
     * Evaluates the call of a method of the own class that returns an address, e.g. {@code this.base(id)} with
     * {@code private base(id) { return `${this.url}/${id}`; }}: its returned expression with the arguments for its
     * parameters, those only known at run time as placeholders.
     */
    private String helper(final JsonNode call, final Scope scope, final int depth) {
        final JsonNode callee = call.path("f");
        if (scope.type() == null || !"p".equals(callee.path("k").asText())
            || !"this".equals(callee.path("o").path("v").asText())) {
            return null;
        }
        final Optional<JsonNode> method = scope.type().member(callee.path("n").asText())
            .filter(member -> "method".equals(member.path("kind").asText()) && member.hasNonNull("r"));
        if (method.isEmpty()) {
            return null;
        }
        final Map<String, String> params = new HashMap<>();
        final JsonNode names = method.get().path("ps");
        for (int index = 0; index < names.size(); index++) {
            final String value = evaluate(call.path("a").path(index), scope, depth + 1);
            params.put(names.get(index).asText(), value == null ? PLACEHOLDER : value);
        }
        return evaluate(method.get().path("r"), new Scope(scope.type().file(), scope.type(), params), depth + 1);
    }

    private String property(final JsonNode expression, final Scope scope, final int depth) {
        final JsonNode owner = expression.path("o");
        final String name = expression.path("n").asText();
        if ("id".equals(owner.path("k").asText()) && "this".equals(owner.path("v").asText())) {
            if (scope.type() == null) {
                return null;
            }
            return scope.type().member(name).filter(member -> "field".equals(member.path("kind").asText()))
                .map(member -> evaluate(member.path("init"), new Scope(scope.type().file(), scope.type(), Map.of()),
                    depth + 1)).orElse(null);
        }
        // a static field of a class of the project, e.g. ApiService.BASE with "static readonly BASE = '/api'"
        final ClassFacts declaring = "id".equals(owner.path("k").asText()) ? classes.get(owner.path("v").asText())
            : null;
        if (declaring != null) {
            return declaring.member(name).filter(member -> "field".equals(member.path("kind").asText()))
                .map(member -> evaluate(member.path("init"), new Scope(declaring.file(), declaring, Map.of()),
                    depth + 1)).orElse(null);
        }
        final JsonNode object = "id".equals(owner.path("k").asText())
            ? constant(scope.file(), owner.path("v").asText()).orElse(null) : null;
        if (object != null && "o".equals(object.path("k").asText()) && object.path("p").has(name)) {
            // e.g. environment.api = `${base}/api`: base is a constant of the file of the environment
            return evaluate(object.path("p").path(name), new Scope(declaringFile(scope.file(),
                owner.path("v").asText()), null, Map.of()), depth + 1);
        }
        return null;
    }

    /**
     * Visits every call and construction ({@code new}) in an expression, also those inside functions, arguments and
     * objects.
     *
     * @param expression the expression
     * @param visitor    receives each call and construction
     */
    public static void calls(final JsonNode expression, final Consumer<JsonNode> visitor) {
        if (expression == null || expression.isNull() || expression.isMissingNode()) {
            return;
        }
        if (expression.isArray()) {
            expression.forEach(item -> calls(item, visitor));
            return;
        }
        if (!expression.isObject()) {
            return;
        }
        if ("c".equals(expression.path("k").asText()) || "new".equals(expression.path("k").asText())) {
            visitor.accept(expression);
        }
        expression.fields().forEachRemaining(field -> {
            if (!"k".equals(field.getKey()) && field.getValue().isContainerNode()) {
                calls(field.getValue(), visitor);
            }
        });
    }
}
