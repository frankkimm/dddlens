package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.processpattern.ProcessPatterns;
import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;

/**
 * Reads the adapters at the edges of the application from the class files of the analysed entries and the class
 * path, with the Java technologies of the run. Without the section {@code adapters} of the configuration only the
 * interfaces of the system are read: controllers and resources, clients, message channels and the database. Classes
 * from sources whose interface could not be recognised because a type of a framework was missing are named as
 * unresolved.
 */
public class AdapterModelAdapter implements AdapterSourcePort {

    private final List<JavaTechnology> technologies;

    /**
     * Creates the adapter with all technologies shipped with dddlens.
     */
    public AdapterModelAdapter() {
        this(shippedTechnologies());
    }

    /**
     * Returns all technologies found on the class path of dddlens, in the order of their identifiers.
     *
     * @return the technologies
     */
    public static List<JavaTechnology> shippedTechnologies() {
        return JavaTechnologies.shipped();
    }

    /**
     * Creates the adapter with the technologies of a run.
     *
     * @param technologies the enabled technologies, in the order of their identifiers
     */
    public AdapterModelAdapter(final List<JavaTechnology> technologies) {
        this.technologies = List.copyOf(technologies);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AdapterModel read(final ArchitectureModel model, final DddlensConfiguration configuration,
            final AnalysisInput input) {
        final AdapterModel adapters;
        try (CodeTypes code = new CodeTypes(input, configuration.basePackage(), CodeTypes.outside(configuration))) {
            final JavaTechnologies javaTechnologies = new JavaTechnologies(technologies, code, new CallSiteCache(code),
                configuration.basePackage(), input.analysisEntries());
            final ProcessesConfig processes = configuration.processes();
            final ProcessCode configured = processes.enabled() && (!processes.workers().isEmpty()
                || !processes.deployments().isEmpty()) ? ProcessPatterns.read(processes, javaTechnologies.code(),
                    new ApplicationSettingsAdapter().read(input)) : ProcessCode.NONE;
            final AdapterModel read = new AdapterFactsReader(code, javaTechnologies, configuration, model, configured)
                .read();
            adapters = read.withProcessCode(read.processCode().withoutOpenIn(ProcessPatterns.registrars(processes)));
        }
        return adapters.withUnresolved(unresolved(input, configuration.basePackage()));
    }

    /**
     * Own classes that refer to a missing type dddlens recognises interfaces by.
     */
    private List<UnresolvedInterface> unresolved(final AnalysisInput input, final String basePackage) {
        final SourceReport sources = input.basis() == null ? null : input.basis().sources();
        if (sources == null) {
            return List.of();
        }
        final String prefix = basePackage.isEmpty() ? "" : basePackage + ".";
        final List<UnresolvedInterface> result = new ArrayList<>();
        for (final Map.Entry<String, SortedSet<String>> missing : sources.missingTypes().entrySet()) {
            if (JavaTechnologies.recognises(technologies, missing.getKey())) {
                missing.getValue().stream().filter(user -> user.startsWith(prefix))
                    .forEach(user -> result.add(new UnresolvedInterface(TypeRef.of(user), missing.getKey())));
            }
        }
        return result;
    }
}
