package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.PartRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Puts the abbreviation of layer and module in front of the class names of a nomnoml diagram, e.g.
 * {@code [<AS> PlaceOrderUseCase <<ApplicationService>>} becomes {@code [<AS> ⟦in:app⟧ PlaceOrderUseCase
 * <<ApplicationService>>}. Boxes and edges are rewritten alike, so that nomnoml still matches them.
 *
 * <p>
 * The diagrams name classes by their simple name. A simple name shared by types with different abbreviations gets
 * none; frames, labels and the legend keep their text. nomnoml cannot escape square brackets in node texts, so the
 * abbreviation stands in the brackets {@code ⟦} and {@code ⟧}.
 * </p>
 */
final class OriginLabels {

    private final Map<String, TypePlacement> byName = new HashMap<>();

    private final boolean showLayer;

    private final boolean showModule;

    private final boolean showPart;

    /** Part the diagram belongs to; types of other parts always carry their part. {@code null} for no part. */
    private final PartRef home;

    /**
     * Creates the rewriting.
     *
     * @param placements layer and module of the types
     * @param display    which parts to show
     */
    OriginLabels(final Map<TypeRef, TypePlacement> placements, final OriginDisplay display) {
        this(placements, display, null);
    }

    /**
     * Creates the rewriting for the diagram of one part: types of other parts carry the abbreviation of their part
     * in addition to what the display shows, so that they stand out as foreign.
     *
     * @param placements layer, module and part of the types
     * @param display    which parts to show
     * @param home       part the diagram belongs to; {@code null} for a diagram without part
     */
    OriginLabels(final Map<TypeRef, TypePlacement> placements, final OriginDisplay display, final PartRef home) {
        this.showLayer = display.showsLayer();
        this.showModule = display.showsModule();
        this.showPart = display.showsPart();
        this.home = home;
        // Simple names first; further labels only where no simple name of another type is the same.
        byName.putAll(unambiguous(placements, type -> Set.of(type.simpleName())));
        final Set<String> simpleNames = new HashSet<>();
        placements.keySet().forEach(type -> simpleNames.add(type.simpleName()));
        unambiguous(placements, OriginLabels::furtherLabels).forEach((label, placement) -> {
            if (!simpleNames.contains(label)) {
                byName.putIfAbsent(label, placement);
            }
        });
    }

    /**
     * Returns further labels a type may have in a diagram: its binary simple name ({@code Outer$Inner}), the name of a
     * nested type alone, and the simple name with the last package segment in front, which the adapter diagrams use for
     * equal simple names of different packages.
     */
    private static Set<String> furtherLabels(final TypeRef type) {
        final Set<String> labels = new java.util.LinkedHashSet<>();
        final String simple = type.simpleName();
        labels.add(simple.replace('.', '$'));
        labels.add(simple.substring(simple.lastIndexOf('.') + 1));
        final String packageName = type.packageName();
        if (!packageName.isEmpty()) {
            labels.add(packageName.substring(packageName.lastIndexOf('.') + 1) + "." + simple);
        }
        labels.remove(simple);
        return labels;
    }

    private Map<String, TypePlacement> unambiguous(final Map<TypeRef, TypePlacement> placements,
            final java.util.function.Function<TypeRef, Set<String>> labels) {
        final Map<String, TypePlacement> result = new HashMap<>();
        final Set<String> ambiguous = new HashSet<>();
        placements.forEach((type, placement) -> {
            for (final String label : labels.apply(type)) {
                final TypePlacement known = result.putIfAbsent(label, placement);
                if (known != null && !abbreviation(known).equals(abbreviation(placement))) {
                    ambiguous.add(label);
                }
            }
        });
        ambiguous.forEach(result::remove);
        return result;
    }

    /**
     * Abbreviations of the names of the boxes of a diagram and the layers, modules and parts they show.
     *
     * @param byName  abbreviation by displayed name; names without abbreviation are missing
     * @param layers  layers shown, in the order of the architecture
     * @param modules modules shown, sorted by name
     * @param parts   parts of the application shown, sorted by name
     */
    record Marks(Map<String, String> byName, List<Layer> layers, List<ModuleRef> modules, List<PartRef> parts) {

        /**
         * Copies the collections.
         *
         * @param byName  abbreviations
         * @param layers  layers
         * @param modules modules
         * @param parts   parts
         */
        Marks {
            byName = Map.copyOf(byName);
            layers = List.copyOf(layers);
            modules = List.copyOf(modules);
            parts = List.copyOf(parts);
        }
    }

    /**
     * Determines the abbreviations of the displayed names of the boxes of a diagram.
     *
     * @param names displayed names
     * @return abbreviations and the layers, modules and parts they show
     */
    Marks marks(final java.util.Collection<String> names) {
        final SortedSet<Layer> layers = new TreeSet<>(Layer.ARCHITECTURE_ORDER);
        final SortedSet<ModuleRef> modules = new TreeSet<>(Comparator.comparing(ModuleRef::name));
        final SortedSet<PartRef> parts = new TreeSet<>(Comparator.comparing(PartRef::name));
        final Map<String, String> byNameMarks = new HashMap<>();
        for (final String name : names) {
            final String abbreviation = abbreviate(name.strip(), layers, modules, parts);
            if (!abbreviation.isEmpty()) {
                byNameMarks.put(name, abbreviation);
            }
        }
        return new Marks(byNameMarks, List.copyOf(layers), List.copyOf(modules), List.copyOf(parts));
    }

    private String abbreviate(final String name, final Set<Layer> layers, final Set<ModuleRef> modules,
            final Set<PartRef> parts) {
        final TypePlacement placement = byName.get(name);
        final String abbreviation = placement == null ? "" : abbreviation(placement);
        if (abbreviation.isEmpty()) {
            return "";
        }
        if (showLayer && placement.layer() != null) {
            layers.add(placement.layer());
        }
        if (showModule && placement.module() != null) {
            modules.add(placement.module());
        }
        if (showsPart(placement) && placement.part() != null) {
            parts.add(placement.part());
        }
        return abbreviation;
    }

    private String abbreviation(final TypePlacement placement) {
        return placement.abbreviation(showLayer, showModule, showsPart(placement));
    }

    private boolean showsPart(final TypePlacement placement) {
        return showPart || home != null && placement.part() != null && !placement.part().equals(home);
    }
}
