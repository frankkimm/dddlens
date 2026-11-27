package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.module.ModuleCut;
import de.kimmlingen.dddlens.domain.module.ModuleLayer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Proposes the parts of an application whose Maven modules are cut by subject: one bounded context per module or
 * aggregating module that holds a subject, and a common part per shared one. The name of a part is the name of its
 * unit without endings of aggregating modules such as {@code -modules} and without the prefix all units share, e.g.
 * {@code shop-catalog} becomes {@code catalog}.
 */
public final class ModulePartitionRule {

    /** Endings of the names of aggregating modules that say nothing about the subject. */
    static final List<String> ENDINGS = List.of("-modules", "-module", "-parent", "-aggregator", "-root");

    /**
     * Applies the rule.
     *
     * @param cut the cut of the modules
     * @return the proposed parts, sorted by name; empty if the modules are not cut by subject
     */
    public List<PartitionProposal> propose(final ModuleCut cut) {
        if (!cut.sliced()) {
            return List.of();
        }
        final List<ModuleCut.Unit> units = new ArrayList<>(cut.subjects());
        units.addAll(cut.shared());
        final List<String> bases = units.stream().map(unit -> stripped(unit.name())).toList();
        final int prefix = commonPrefix(bases);
        final List<PartitionProposal> result = new ArrayList<>();
        final Set<String> taken = new HashSet<>();
        for (int index = 0; index < units.size(); index++) {
            final ModuleCut.Unit unit = units.get(index);
            String name = bases.get(index).substring(prefix);
            if (name.isEmpty() || !taken.add(name)) {
                name = unit.name();
                taken.add(name);
            }
            final boolean common = cut.shared().contains(unit);
            result.add(new PartitionProposal(name, null, reason(unit, common), unit.modules(), common));
        }
        return result.stream().sorted((first, second) -> first.name().compareTo(second.name())).toList();
    }

    private static String reason(final ModuleCut.Unit unit, final boolean common) {
        if (common) {
            return (unit.aggregating() ? "aggregating module " + unit.name() + " " : "module ")
                + "without a subject of its own, used by at least two subjects";
        }
        final String layers = unit.layers().stream().map(ModulePartitionRule::layer)
            .collect(Collectors.joining(", "));
        if (unit.named()) {
            return "aggregating module " + unit.name() + " with " + unit.modules().size() + " modules whose names tell "
                + layers + ", name without layer";
        }
        return (unit.aggregating() ? "aggregating module " + unit.name() + " with " + unit.modules().size()
            + " modules" : "module") + " with " + layers + ", name without layer";
    }

    private static String layer(final ModuleLayer layer) {
        return layer == ModuleLayer.INBOUND_ADAPTER ? "adapters" : layer.name().toLowerCase(Locale.ROOT);
    }

    /**
     * The name without an ending of aggregating modules.
     *
     * @param name name of a module
     * @return the name without the ending
     */
    static String stripped(final String name) {
        for (final String ending : ENDINGS) {
            if (name.endsWith(ending) && name.length() > ending.length()) {
                return name.substring(0, name.length() - ending.length());
            }
        }
        return name;
    }

    /**
     * The length of the leading parts all names share, up to and with a {@code -}, {@code _} or {@code .}; 0 if one
     * name would be left empty.
     */
    private static int commonPrefix(final List<String> names) {
        if (names.size() < 2) {
            return 0;
        }
        final String first = names.getFirst();
        int length = 0;
        for (int index = 0; index < first.length(); index++) {
            final int at = index;
            if (!names.stream().allMatch(name -> name.length() > at && name.charAt(at) == first.charAt(at))) {
                break;
            }
            if (Arrays.asList('-', '_', '.').contains(first.charAt(index))) {
                length = index + 1;
            }
        }
        final int found = length;
        return names.stream().anyMatch(name -> name.length() <= found) ? 0 : found;
    }
}
