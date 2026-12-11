package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.LayerRule;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Places every type in a layer and a module.
 *
 * <ul>
 * <li>Layer: the most specific configured rule whose package pattern matches; without one the most specific of the
 * default rules ({@code domain..}, {@code application..}, {@code application.port.in..},
 * {@code application.port.out..}, the same ports below a part, {@code adapter.in..}, {@code adapter.out..} below the
 * base package); without one the first package segment below the base package, as name and abbreviation. A type in
 * or outside the base package has no layer.</li>
 * <li>Module: the archive a type was read from without version and extension, or the folder of the build module of a
 * class directory ({@code <module>/target/classes}); otherwise the last folder. Abbreviations are configured or
 * derived: the package segments ({@code -}) common to all modules are left out, the remaining segments give their
 * initials ({@code adapter-in-web} becomes {@code aiw}), a single remaining segment its first three letters;
 * collisions get the suffixes {@code 2}, {@code 3} in the order of the names.</li>
 * </ul>
 */
public class PlacementService {

    private static final Pattern VERSION = Pattern.compile("-\\d.*$");

    private static final Set<String> ARCHIVES = Set.of(".jar", ".war", ".zip");

    private final String basePackage;

    private final List<LayerRule> configured;

    private final List<LayerRule> defaults;

    private final Map<String, String> moduleAbbreviations;

    /**
     * Creates the service.
     *
     * @param basePackage         base package of the application, may be empty
     * @param configured          configured layers; they win over the defaults
     * @param moduleAbbreviations configured abbreviations by module name
     */
    public PlacementService(final String basePackage, final List<LayerRule> configured,
            final Map<String, String> moduleAbbreviations) {
        this.basePackage = basePackage == null ? "" : basePackage;
        this.configured = List.copyOf(configured);
        this.moduleAbbreviations = new LinkedHashMap<>(moduleAbbreviations);
        this.defaults = this.basePackage.isEmpty() ? List.of() : List.of(
            rule("domain..", Layer.DOMAIN),
            rule("application..", Layer.APPLICATION),
            rule("application.port.in..", Layer.INBOUND_PORT),
            rule("application.port.out..", Layer.OUTBOUND_PORT),
            // ports below a part of the application (part before layer)
            rule("application..port.in..", Layer.INBOUND_PORT),
            rule("application..port.out..", Layer.OUTBOUND_PORT),
            rule("adapter.in..", Layer.INBOUND_ADAPTER),
            rule("adapter.out..", Layer.OUTBOUND_ADAPTER));
    }

    /**
     * Places the types.
     *
     * @param origins every type with the class directory or archive it was read from; an empty origin means unknown
     * @return the placements of the types with a layer or a module, sorted by type
     * @throws IllegalArgumentException if configured rules of the same specificity assign different layers to a type
     */
    public SortedMap<TypeRef, TypePlacement> placements(final Map<TypeRef, String> origins) {
        return placements(origins, Map.of());
    }

    /**
     * Places the types with known names of their modules, e.g. the artifacts of class folders.
     *
     * @param origins every type with the class directory or archive it was read from; an empty origin means unknown
     * @param names   the module of an origin; an origin missing here is named by {@link #moduleName(String)}
     * @return the placements of the types with a layer or a module, sorted by type
     * @throws IllegalArgumentException if configured rules of the same specificity assign different layers to a type
     */
    public SortedMap<TypeRef, TypePlacement> placements(final Map<TypeRef, String> origins,
            final Map<String, String> names) {
        final Function<String, String> nameOf = origin -> origin != null && names.containsKey(origin)
            ? names.get(origin) : moduleName(origin);
        final SortedSet<String> moduleNames = new TreeSet<>();
        origins.values().stream().map(nameOf).filter(Objects::nonNull).forEach(moduleNames::add);
        final Map<String, ModuleRef> modules = modules(moduleNames);
        final SortedMap<TypeRef, TypePlacement> placements = new TreeMap<>();
        origins.forEach((type, origin) -> {
            final String module = nameOf.apply(origin);
            final TypePlacement placement = new TypePlacement(layer(type), module == null ? null : modules.get(module));
            if (!placement.isEmpty()) {
                placements.put(type, placement);
            }
        });
        return placements;
    }

    /**
     * Returns the layer of a type.
     *
     * @param type the type
     * @return the layer, {@code null} for types in or outside the base package
     * @throws IllegalArgumentException if configured rules of the same specificity assign different layers
     */
    public Layer layer(final TypeRef type) {
        final String packageName = type.packageName();
        if (basePackage.isEmpty() || !packageName.startsWith(basePackage + ".")) {
            return null;
        }
        final Layer fromConfiguration = mostSpecific(configured, packageName, type);
        if (fromConfiguration != null) {
            return fromConfiguration;
        }
        final Layer fromDefaults = mostSpecific(defaults, packageName, type);
        if (fromDefaults != null) {
            return fromDefaults;
        }
        final String segment = packageName.substring(basePackage.length() + 1).split("\\.")[0];
        return new Layer(segment, segment);
    }

    /**
     * Returns the name of the module of an origin.
     *
     * @param origin class directory or archive; {@code null} or empty for unknown
     * @return the module name, {@code null} if unknown
     */
    public static String moduleName(final String origin) {
        if (origin == null || origin.isBlank()) {
            return null;
        }
        final List<String> segments = Arrays.stream(origin.replace('\\', '/').split("/"))
            .filter(segment -> !segment.isEmpty()).toList();
        if (segments.isEmpty()) {
            return null;
        }
        final String last = segments.getLast();
        for (final String extension : ARCHIVES) {
            if (last.endsWith(extension) && last.length() > extension.length()) {
                return VERSION.matcher(last.substring(0, last.length() - extension.length())).replaceFirst("");
            }
        }
        final int size = segments.size();
        if (size >= 3 && ("classes".equals(last) || "test-classes".equals(last))
            && "target".equals(segments.get(size - 2))) {
            return segments.get(size - 3);
        }
        return last;
    }

    private Map<String, ModuleRef> modules(final SortedSet<String> names) {
        final Map<String, ModuleRef> modules = new LinkedHashMap<>();
        final Set<String> used = new HashSet<>();
        names.stream().filter(moduleAbbreviations::containsKey).forEach(name -> used.add(moduleAbbreviations.get(name)));
        final int common = names.size() > 1 ? commonSegments(names) : 0;
        for (final String name : names) {
            String abbreviation = moduleAbbreviations.get(name);
            if (abbreviation == null) {
                abbreviation = unique(derive(name, common), used);
                used.add(abbreviation);
            }
            modules.put(name, new ModuleRef(name, abbreviation));
        }
        return modules;
    }

    private static String derive(final String name, final int common) {
        final List<String> segments = Arrays.stream(name.split("-")).filter(segment -> !segment.isEmpty()).toList();
        final List<String> rest = segments.size() > common ? segments.subList(common, segments.size())
            : List.of(segments.isEmpty() ? name : segments.getLast());
        if (rest.size() == 1) {
            final String segment = rest.getFirst();
            return segment.substring(0, Math.min(3, segment.length()));
        }
        return rest.stream().map(segment -> segment.substring(0, 1)).collect(Collectors.joining());
    }

    private static String unique(final String abbreviation, final Set<String> used) {
        if (!used.contains(abbreviation)) {
            return abbreviation;
        }
        int suffix = 2;
        while (used.contains(abbreviation + suffix)) {
            suffix++;
        }
        return abbreviation + suffix;
    }

    private static int commonSegments(final SortedSet<String> names) {
        final List<List<String>> split = names.stream().map(name -> List.of(name.split("-"))).toList();
        final int shortest = split.stream().mapToInt(List::size).min().orElse(0);
        int common = 0;
        while (common < shortest - 1) {
            final String segment = split.getFirst().get(common);
            final int index = common;
            if (!split.stream().allMatch(parts -> parts.get(index).equals(segment))) {
                break;
            }
            common++;
        }
        return common;
    }

    private static Layer mostSpecific(final List<LayerRule> rules, final String packageName, final TypeRef type) {
        final List<LayerRule> matching = rules.stream().filter(rule -> rule.matches(packageName)).toList();
        if (matching.isEmpty()) {
            return null;
        }
        final int best = matching.stream().mapToInt(LayerRule::specificity).max().orElseThrow();
        final List<Layer> layers = new ArrayList<>();
        matching.stream().filter(rule -> rule.specificity() == best).map(LayerRule::layer).distinct()
            .forEach(layers::add);
        if (layers.size() > 1) {
            throw new IllegalArgumentException(type + ": layer rules of the same specificity assign different layers: "
                + layers.stream().map(Layer::name).collect(Collectors.joining(", ")) + ".");
        }
        return layers.getFirst();
    }

    private LayerRule rule(final String pattern, final Layer layer) {
        return new LayerRule(PackagePattern.relativeTo(basePackage, pattern), layer);
    }
}
