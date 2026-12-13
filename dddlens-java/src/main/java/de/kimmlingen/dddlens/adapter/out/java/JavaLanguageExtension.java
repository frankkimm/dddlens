package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.AdapterCodeAdapter;
import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.AdapterModelAdapter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.dlc.DlcSequenceDiagramAdapter;
import de.kimmlingen.dddlens.adapter.out.java.liquibase.LiquibaseForeignKeysAdapter;
import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import de.kimmlingen.dddlens.adapter.out.java.settings.EnvironmentNames;
import de.kimmlingen.dddlens.adapter.out.java.sources.EcjSourceCompilationAdapter;
import de.kimmlingen.dddlens.adapter.out.java.sources.SourceFileAdapter;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.ApplicationSettingsPort;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.SchemaPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.WovenSequenceDiagramPort;
import de.kimmlingen.dddlens.application.exploration.port.out.SourceFilePort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.EnhancementPort;
import de.kimmlingen.dddlens.application.rolemodel.port.out.TypeInventoryPort;
import de.kimmlingen.dddlens.application.workspace.port.out.SourceCompilationPort;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import de.kimmlingen.dddlens.spi.ExtensionContext;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import de.kimmlingen.dddlens.spi.LanguageExtension;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The language Java: class files and archives, sources compiled without a build, sequences from the static call
 * analysis of DomainLifeCycles.
 */
public class JavaLanguageExtension implements LanguageExtension {

    /** Identifier of the language. */
    public static final String ID = "java";

    private List<JavaTechnology> technologies;

    private List<JavaTechnology> switchedOff = List.of();

    /**
     * Creates the extension; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public JavaLanguageExtension() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtIn(ID, ExtensionKind.LANGUAGE);
    }

    @Override
    public void initialise(final ExtensionContext context) {
        technologies = context.extensions(JavaTechnology.class);
        switchedOff = context.switchedOff(JavaTechnology.class);
    }

    @Override
    public TypeInventoryPort typeInventory() {
        return new ClassFileInventoryAdapter();
    }

    @Override
    public AdapterSourcePort adapterSource() {
        return technologies == null ? new AdapterModelAdapter() : new AdapterModelAdapter(technologies);
    }

    @Override
    public AdapterCodePort adapterCode() {
        return technologies == null ? new AdapterCodeAdapter() : new AdapterCodeAdapter(technologies);
    }

    @Override
    public EnhancementPort enhancement() {
        return new EnhancementAdapter();
    }

    @Override
    public WovenSequenceDiagramPort wovenSequences(final AdapterCodePort code) {
        return new DlcSequenceDiagramAdapter(code);
    }

    @Override
    public SchemaPort schema() {
        return new LiquibaseForeignKeysAdapter();
    }

    @Override
    public ApplicationSettingsPort settings() {
        return new ApplicationSettingsAdapter();
    }

    @Override
    public SourceCompilationPort sourceCompilation() {
        return new EcjSourceCompilationAdapter();
    }

    @Override
    public SourceFilePort sourceFiles() {
        return new SourceFileAdapter();
    }

    /** {@inheritDoc}. The rules of MicroProfile Config, which Quarkus follows, and of Spring. */
    @Override
    public List<String> environmentNames(final String key) {
        return EnvironmentNames.of(key);
    }

    @Override
    public TechnologyHints hints() {
        final TechnologyHints.Builder hints = TechnologyHints.builder();
        (technologies == null ? AdapterModelAdapter.shippedTechnologies() : technologies)
            .forEach(technology -> technology.hints(hints));
        // The libraries of switched off technologies, so that a project using them learns what it misses.
        final Map<String, String> missing = new LinkedHashMap<>();
        for (final JavaTechnology technology : switchedOff) {
            final TechnologyHints.Builder own = TechnologyHints.builder();
            technology.hints(own);
            own.build().libraryGroups().keySet().forEach(prefix -> missing.putIfAbsent(prefix,
                technology.describe().id()));
        }
        return hints.build().withSwitchedOff(missing);
    }
}
