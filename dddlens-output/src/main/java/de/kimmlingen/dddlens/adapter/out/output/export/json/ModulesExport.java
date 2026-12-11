package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.kimmlingen.dddlens.domain.module.ExternalDependency;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.ModuleCut;
import de.kimmlingen.dddlens.domain.module.ModuleFacts;
import java.util.List;

/**
 * The Maven modules in the model export.
 *
 * @param modules       the modules with layer, shares and groups of their libraries
 * @param dependencies  the dependencies between the modules with the result of their check
 * @param possibleParts modules with types of domain, application and adapters
 * @param cut           the cut by subject; left out for modules cut by layer
 */
record ModulesExport(List<ModuleExport> modules, List<DependencyExport> dependencies, List<String> possibleParts,
        @JsonInclude(JsonInclude.Include.NON_NULL) CutExport cut) {

    /**
     * Converts the modules of the model; {@code null} with fewer than two analysed modules, so that the export stays
     * as before.
     *
     * @param facts the modules
     * @return the export or {@code null}
     */
    static ModulesExport of(final ModuleFacts facts) {
        if (!facts.active()) {
            return null;
        }
        return new ModulesExport(facts.modules().stream().map(module -> new ModuleExport(module.name(),
            module.coordinate(), module.analysed(), module.layer() == null ? null : module.layer().name(),
            module.configured() ? Boolean.TRUE : null,
            module.shares().stream().map(share -> new ShareExport(share.layer().name(), share.count(),
                share.percent())).toList(),
            module.external().stream().map(ExternalDependency::group).filter(LibraryGroup::blockedInDomain)
                .distinct().sorted().map(LibraryGroup::name).toList(),
            module.external().stream().map(ExternalDependency::coordinate).toList(), module.group())).toList(),
            facts.dependencies().stream().map(dependency -> new DependencyExport(dependency.from(),
                dependency.to(), dependency.scope(), dependency.assessment().name())).toList(),
            facts.possibleParts(), CutExport.of(facts.cut()));
    }

    /**
     * A module.
     *
     * @param name       name
     * @param coordinate group and artifact; left out if unknown
     * @param analysed   whether its types were analysed
     * @param layer      layer; left out for a module not analysed
     * @param configured {@code true} if the layer is set in the configuration; left out otherwise
     * @param shares     layers of its types with a role
     * @param libraries  groups of its libraries but the others
     * @param external   coordinates of its libraries
     * @param group      the aggregating module it stands in; left out directly below the one of the project
     */
    record ModuleExport(String name, @JsonInclude(JsonInclude.Include.NON_NULL) String coordinate, boolean analysed,
            @JsonInclude(JsonInclude.Include.NON_NULL) String layer,
            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean configured, List<ShareExport> shares,
            List<String> libraries, List<String> external,
            @JsonInclude(JsonInclude.Include.NON_NULL) String group) {
    }

    /**
     * Share of a layer.
     *
     * @param layer   layer
     * @param count   number of types
     * @param percent share in percent
     */
    record ShareExport(String layer, int count, int percent) {
    }

    /**
     * A dependency between two modules.
     *
     * @param from       depending module
     * @param to         module depended on
     * @param scope      Maven scope
     * @param assessment result of the check
     */
    record DependencyExport(String from, String to, String scope, String assessment) {
    }

    /**
     * The cut by subject.
     *
     * @param subjects modules or aggregating modules that hold a subject each
     * @param shared   modules or aggregating modules that at least two subjects depend on
     */
    record CutExport(List<UnitExport> subjects, List<UnitExport> shared) {

        /**
         * Converts the cut.
         *
         * @param cut the cut
         * @return the export; {@code null} for modules cut by layer
         */
        static CutExport of(final ModuleCut cut) {
            if (!cut.sliced()) {
                return null;
            }
            return new CutExport(cut.subjects().stream().map(UnitExport::of).toList(),
                cut.shared().stream().map(UnitExport::of).toList());
        }
    }

    /**
     * A unit of the cut.
     *
     * @param name        name of the module or aggregating module
     * @param aggregating {@code true} for an aggregating module
     * @param modules     its analysed modules
     * @param layers      the layers of their types with a role, or of the names of the modules
     * @param named       {@code true} if the names of the modules tell the layers
     */
    record UnitExport(String name, boolean aggregating, List<String> modules, List<String> layers,
            @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean named) {

        /**
         * Converts a unit.
         *
         * @param unit the unit
         * @return the export
         */
        static UnitExport of(final ModuleCut.Unit unit) {
            return new UnitExport(unit.name(), unit.aggregating(), unit.modules(), unit.layers().stream()
                .map(layer -> layer.adapter() ? "ADAPTER" : layer.name()).toList(), unit.named());
        }
    }
}
