package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.application.model.AnalysisInput;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.SourceReport;
import de.kimmlingen.dddlens.application.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

/**
 * Reads the adapters at the edges of the application from the class files of the analysed entries and the class
 * path. Without the section {@code adapters} of the configuration only the interfaces of the system are read:
 * controllers and resources, clients, message channels and the database. Classes from sources whose interface could
 * not be recognised because a type of a framework was missing are named as unresolved.
 */
public class AdapterModelAdapter implements AdapterSourcePort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public AdapterModel read(final ArchitectureModel model, final DddlensConfiguration configuration,
            final AnalysisInput input) {
        final AdapterModel adapters;
        try (CodeTypes code = new CodeTypes(input, configuration.basePackage())) {
            adapters = new AdapterFactsReader(code, configuration, model, input.analysisEntries()).read();
        }
        return adapters.withUnresolved(unresolved(input, configuration.basePackage()));
    }

    /**
     * Own classes that refer to a missing type dddlens recognises interfaces by.
     */
    private static List<UnresolvedInterface> unresolved(final AnalysisInput input, final String basePackage) {
        final SourceReport sources = input.basis() == null ? null : input.basis().sources();
        if (sources == null) {
            return List.of();
        }
        final String prefix = basePackage.isEmpty() ? "" : basePackage + ".";
        final List<UnresolvedInterface> result = new ArrayList<>();
        for (final Map.Entry<String, SortedSet<String>> missing : sources.missingTypes().entrySet()) {
            if (FrameworkCatalog.recognisesInterfaces(missing.getKey())) {
                missing.getValue().stream().filter(user -> user.startsWith(prefix))
                    .forEach(user -> result.add(new UnresolvedInterface(TypeRef.of(user), missing.getKey())));
            }
        }
        return result;
    }
}
