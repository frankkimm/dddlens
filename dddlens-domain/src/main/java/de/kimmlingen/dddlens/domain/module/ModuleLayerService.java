package de.kimmlingen.dddlens.domain.module;

import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Assigns each module its layer from the layers of its types with a role: a layer with at least {@value #MAJORITY} %
 * of them, otherwise {@link ModuleLayer#MIXED}; without types with a role {@link ModuleLayer#UNDETERMINED}. A layer
 * set in the configuration takes precedence. Modules with types of domain, application and adapters (inbound and
 * outbound count as one) are possible parts; the cut by subject is told from the layers as well.
 */
public final class ModuleLayerService {

    /** Share in percent from which a layer is the layer of the module. */
    public static final int MAJORITY = 60;

    /** Number of layers from which a module is a possible part of its own. */
    static final int PART_LAYERS = 3;

    /**
     * Tells the layer of a type from its role.
     *
     * @param role the role
     * @return the layer; empty for a role that tells none
     */
    public static Optional<ModuleLayer> layerOf(final Role role) {
        return Optional.ofNullable(switch (role) {
            case AGGREGATE_ROOT, ENTITY, VALUE_OBJECT, IDENTITY, DOMAIN_EVENT, DOMAIN_SERVICE -> ModuleLayer.DOMAIN;
            case REPOSITORY, APPLICATION_SERVICE, DOMAIN_COMMAND, READ_MODEL, QUERY_HANDLER, OUTBOUND_SERVICE,
                APPLICATION_MODEL, PORT, PRIMARY_PORT, SECONDARY_PORT -> ModuleLayer.APPLICATION;
            case PRIMARY_ADAPTER -> ModuleLayer.INBOUND_ADAPTER;
            case SECONDARY_ADAPTER -> ModuleLayer.OUTBOUND_ADAPTER;
            default -> null;
        });
    }

    /**
     * Assigns the layers.
     *
     * @param facts    the modules
     * @param types    per module the number of its types per layer
     * @param settings the settings with the layers set in the configuration
     * @return the modules with their layers and the possible parts
     */
    public ModuleFacts assign(final ModuleFacts facts, final Map<String, Map<ModuleLayer, Integer>> types,
            final ModuleSettings settings) {
        final List<ModuleInfo> modules = new ArrayList<>();
        final List<String> parts = new ArrayList<>();
        for (final ModuleInfo module : facts.modules()) {
            final Map<ModuleLayer, Integer> counts = types.getOrDefault(module.name(), Map.of());
            final List<LayerShare> shares = shares(counts);
            final ModuleLayer configured = settings.layers().get(module.name());
            if (configured != null) {
                modules.add(module.withLayer(configured, true, shares));
            } else {
                modules.add(module.withLayer(layer(shares), false, shares));
            }
            if (shares.stream().map(share -> share.layer().adapter() ? ModuleLayer.INBOUND_ADAPTER : share.layer())
                .distinct().count() >= PART_LAYERS) {
                parts.add(module.name());
            }
        }
        final ModuleFacts layered = new ModuleFacts(modules, facts.dependencies(), facts.violations(), parts);
        return layered.withCut(new ModuleCutService().cut(layered));
    }

    private static ModuleLayer layer(final List<LayerShare> shares) {
        if (shares.isEmpty()) {
            return ModuleLayer.UNDETERMINED;
        }
        final LayerShare largest = shares.getFirst();
        return largest.percent() >= MAJORITY ? largest.layer() : ModuleLayer.MIXED;
    }

    private static List<LayerShare> shares(final Map<ModuleLayer, Integer> counts) {
        final int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            return List.of();
        }
        final Map<ModuleLayer, Integer> sorted = new EnumMap<>(counts);
        return sorted.entrySet().stream().filter(entry -> entry.getValue() > 0)
            .map(entry -> new LayerShare(entry.getKey(), entry.getValue(),
                (int) Math.round(entry.getValue() * 100.0 / total)))
            .sorted(Comparator.comparingInt(LayerShare::count).reversed()
                .thenComparing(share -> share.layer().ordinal()))
            .toList();
    }
}
