package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.diagrams.model.GeneratedOutput;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelExportPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.OutputPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ReportPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.testsupport.RenderingFixture;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DocumentationService")
class DocumentationServiceTest {

    private static final TypeRef ORDER = TypeRef.of("com.example.domain.Order");

    private static final TypeRef RESOURCE = TypeRef.of("com.example.adapter.in.OrderResource");

    private static final Path CONFIG = Path.of("dddlens.yaml");

    private static final AnalysisInput INPUT = new AnalysisInput(null, null);

    private static final Path OUTPUT = Path.of("out");

    private final List<String> calls = new ArrayList<>();

    private final List<ArchitectureModel> reported = new ArrayList<>();

    private final List<ArchitectureModel> exported = new ArrayList<>();

    private final List<Diagram> writtenDiagrams = new ArrayList<>();

    private final List<Document> writtenDocuments = new ArrayList<>();

    private final List<Set<String>> obsolete = new ArrayList<>();

    private final List<RenderingEnvironment> environments = new ArrayList<>();

    private final AdapterSourcePort adapterSource = (model, configuration, input) -> {
        calls.add("adapters after " + model.types().size() + " types");
        return new AdapterModel(null, null,
            List.of(new InboundAdapterInfo(RESOURCE, null, null, null, null)), null, null, null, null);
    };

    private final ReportPort reportPort = (model, environment) -> {
        reported.add(model);
        return new Document("report.md", "report with " + model.findings().size() + " findings");
    };

    private final ModelExportPort exportPort = (model, environment) -> {
        exported.add(model);
        return new Document(DiagramNaming.of(environment.configuration().output()).modelExportFile(), "{}");
    };

    private final OutputPort outputPort = (directory, diagrams, documents, obsoleteFiles, environment) -> {
        writtenDiagrams.addAll(diagrams);
        writtenDocuments.addAll(documents);
        obsolete.add(obsoleteFiles);
        environments.add(environment);
        return List.of(directory.resolve("report.md"));
    };

    @Nested
    @DisplayName("buildModel")
    class BuildModel {

        @Test
        @DisplayName("builds the role model first and then adds the adapters at the edges")
        void shouldAddAdaptersToTheModel() {
            final BuiltModel result = service(configuration(1, true), new RenderingFixture())
                .buildModel(CONFIG, INPUT, false);

            assertThat(result.model().types()).containsOnlyKeys(ORDER);
            assertThat(result.model().adapters().inbound()).extracting(InboundAdapterInfo::type)
                .containsExactly(RESOURCE);
            assertThat(result.configuration().basePackage()).isEqualTo("com.example");
            assertThat(calls).containsExactly("configuration", "inventory", "adapters after 1 types");
        }

        @Test
        @DisplayName("reads the interfaces of the system also when the configuration has no section adapters")
        void shouldBuildModelWithoutAdapters() {
            service(configuration(1, false), new RenderingFixture()).buildModel(CONFIG, INPUT, false);

            assertThat(calls).containsExactly("configuration", "inventory", "adapters after 1 types");
        }

        @Test
        @DisplayName("rejects an unsupported configuration version before reading any type")
        void shouldRejectUnsupportedVersion() {
            final DocumentationService service = service(configuration(2, true), new RenderingFixture());

            assertThatThrownBy(() -> service.buildModel(CONFIG, INPUT, false))
                .isInstanceOf(DddlensException.class).hasMessageContaining("version 2");
            assertThat(calls).containsExactly("configuration");
        }

        @Test
        @DisplayName("builds the same model from a configuration in memory as from the file")
        void shouldBuildSameModelFromConfigurationInMemory() {
            final DddlensConfiguration configuration = configuration(1, true);
            final DocumentationService service = service(configuration, new RenderingFixture());

            final BuiltModel fromFile = service.buildModel(CONFIG, INPUT, false);
            calls.clear();
            final BuiltModel inMemory = service.buildModel(configuration, INPUT, false);
            final BuiltModel withTypes = service.buildModel(configuration, service.readTypes(INPUT), INPUT, false);

            assertThat(inMemory).isEqualTo(fromFile);
            assertThat(withTypes).isEqualTo(fromFile);
            assertThat(calls).containsExactly("inventory", "adapters after 1 types", "inventory",
                "adapters after 1 types");
        }

        @Test
        @DisplayName("rejects an unsupported version of a configuration in memory before reading any type")
        void shouldRejectUnsupportedVersionInMemory() {
            final DocumentationService service = service(configuration(2, false), new RenderingFixture());

            assertThatThrownBy(() -> service.buildModel(configuration(2, false), INPUT, false))
                .isInstanceOf(DddlensException.class).hasMessageContaining("version 2");
            assertThat(calls).isEmpty();
        }
    }

    @Nested
    @DisplayName("generate")
    class Generate {

        @Test
        @DisplayName("writes the rendered diagrams and the report and returns the report file")
        void shouldWriteDiagramsAndReport() {
            final GeneratedOutput result = generate(new RenderingFixture(),
                RenderingFixture.model(Role.AGGREGATE_ROOT), output(null, false));

            assertThat(result.successful()).isTrue();
            assertThat(result.report()).isEqualTo(OUTPUT.resolve("report.md"));
            assertThat(result.files()).containsExactly(OUTPUT.resolve("report.md"));
            assertThat(writtenDiagrams).extracting(diagram -> diagram.spec().id()).containsExactly("overview");
            assertThat(writtenDocuments).extracting(Document::fileName).containsExactly("report.md");
            assertThat(environments).singleElement()
                .satisfies(environment -> assertThat(environment.enhancedClasses())
                    .isEqualTo(OUTPUT.resolve("enhanced-classes")));
        }

        @Test
        @DisplayName("writes only report and export for a model with error findings")
        void shouldWriteOnlyDocumentsForModelWithErrors() {
            final Finding error = RenderingFixture.error();

            final GeneratedOutput result = generate(new RenderingFixture(),
                RenderingFixture.model(Role.AGGREGATE_ROOT, error), output(null, true));

            assertThat(result.successful()).isFalse();
            assertThat(result.errorCount()).isOne();
            assertThat(result.warningCount()).isZero();
            assertThat(result.findings()).containsExactly(error);
            assertThat(writtenDiagrams).isEmpty();
            assertThat(writtenDocuments).extracting(Document::fileName).containsExactly("report.md", "model.json");
            assertThat(writtenDocuments.get(0).content()).isEqualTo("report with 1 findings");
        }

        @Test
        @DisplayName("passes findings raised while rendering to report, export and result")
        void shouldReportFindingsOfRendering() {
            final RenderingFixture fixture = new RenderingFixture()
                .failingSequences(new IllegalStateException("rejected"));

            final GeneratedOutput result = generate(fixture, RenderingFixture.model(Role.AGGREGATE_ROOT),
                output(null, true));

            assertThat(result.findings()).extracting(Finding::category)
                .containsExactly(FindingCategory.DLC_REJECTED);
            // The rejection is a warning: the sequences come from the own model, the run succeeds.
            assertThat(result.successful()).isTrue();
            assertThat(reported).singleElement()
                .satisfies(model -> assertThat(model.findings()).extracting(Finding::category)
                    .containsExactly(FindingCategory.DLC_REJECTED));
            assertThat(exported).containsExactlyElementsOf(reported);
        }

        @Test
        @DisplayName("writes the export next to the report and removes the export of the other naming scheme")
        void shouldWriteModelExport() {
            generate(new RenderingFixture(), RenderingFixture.model(Role.AGGREGATE_ROOT), output(null, true));
            generate(new RenderingFixture(), RenderingFixture.model(Role.AGGREGATE_ROOT),
                output(DiagramNaming.LEGACY_DE, true));

            assertThat(writtenDocuments).extracting(Document::fileName)
                .containsExactly("report.md", "model.json", "report.md", "modell.json");
            assertThat(obsolete).containsExactly(Set.of("modell.json"), Set.of("model.json"));
        }

        @Test
        @DisplayName("writes no export and removes earlier exports when the export is switched off")
        void shouldRemoveExportWhenSwitchedOff() {
            generate(new RenderingFixture(), RenderingFixture.model(Role.AGGREGATE_ROOT), output(null, false));

            assertThat(exported).isEmpty();
            assertThat(writtenDocuments).extracting(Document::fileName).containsExactly("report.md");
            assertThat(obsolete).containsExactly(Set.of("model.json", "modell.json"));
        }

        private GeneratedOutput generate(final RenderingFixture fixture, final ArchitectureModel model,
                final DddlensConfiguration.OutputConfig output) {
            final DddlensConfiguration configuration = RenderingFixture.configuration(fixture.failsSequences(), false, output);
            return service(configuration, fixture).generate(new BuiltModel(model, configuration), INPUT, OUTPUT);
        }
    }

    private DocumentationService service(final DddlensConfiguration configuration, final RenderingFixture fixture) {
        final var types = new TreeMap<TypeRef, TypeInfo>();
        types.put(ORDER, TypeInfo.of(ORDER, TypeKind.CLASS));
        return new DocumentationService(
            file -> {
                calls.add("configuration");
                return configuration;
            },
            input -> {
                calls.add("inventory");
                return new TypeInventory(types);
            },
            new ModelAssemblyService(List.of()),
            new AdapterModelService(adapterSource, (input, directory) -> List.of()),
            fixture.service(), reportPort, exportPort, outputPort);
    }

    private static DddlensConfiguration configuration(final int version, final boolean adapters) {
        final var adapterConfig = adapters
            ? new DddlensConfiguration.AdaptersConfig(null, "adapter.in..", null, null, null, null, null) : null;
        return new DddlensConfiguration(version, "com.example", null, null, null, null, null, adapterConfig, null,
            null);
    }

    private static DddlensConfiguration.OutputConfig output(final String fileNames, final boolean modelExport) {
        return new DddlensConfiguration.OutputConfig(null, null, null, null, fileNames, null, null, null,
            modelExport);
    }
}
