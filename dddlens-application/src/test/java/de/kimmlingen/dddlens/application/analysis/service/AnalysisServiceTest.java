package de.kimmlingen.dddlens.application.analysis.service;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOptions;
import de.kimmlingen.dddlens.application.analysis.model.AnalysisOutcome;
import de.kimmlingen.dddlens.application.analysis.model.ConfigurationDraft;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.analysis.port.out.ConfigurationWriterPort;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.application.testsupport.FixedAnalysisReport;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import de.kimmlingen.dddlens.domain.analysis.AdapterStructure;
import de.kimmlingen.dddlens.domain.analysis.AnalysisStatus;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.PartitionProposal;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileCharacteristic;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("AnalysisService")
class AnalysisServiceTest {

    private static final String BASE = "com.example.shop";
    private static final Path CONFIG = Path.of("app", "dddlens.yaml");
    private static final Path ANALYSIS = Path.of("app", "target", "dddlens", "analysis");
    private static final Evidence PACKAGE = Evidence.of(EvidenceKind.PACKAGE, "domain..");
    private static final Evidence SIGNATURE = Evidence.of(EvidenceKind.SIGNATURE, "single method");

    private final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
    private final Map<Path, String> existingFiles = new HashMap<>();
    private final Map<Path, ConfigurationDraft> written = new HashMap<>();
    private final List<Path> removed = new ArrayList<>();
    private final List<Document> documents = new ArrayList<>();
    private final List<RoleCandidate> candidates = new ArrayList<>();
    private DddlensConfiguration existingConfiguration;
    private boolean fileAppears;
    private boolean foreignKeys;
    private double score = 0.9;
    private StructureProposal structure;

    @Test
    @DisplayName("writes the configuration where the run looks for it, then report and export")
    void shouldWriteConfigurationWithoutExistingOne() {
        shop();

        final AnalysisService.Analysis analysis = service().analyze(input(), CONFIG, ANALYSIS,
            AnalysisOptions.DEFAULT);

        assertThat(written).containsOnlyKeys(CONFIG);
        assertThat(removed).containsExactly(ANALYSIS.resolve("dddlens.proposed.yaml"));
        assertThat(analysis.configurationWritten()).isEqualTo(CONFIG);
        assertThat(analysis.proposalFile()).isNull();
        assertThat(documents).extracting(Document::fileName).containsExactly("report.md", "export.json",
            "analysis-report.html");
        assertThat(analysis.report()).isEqualTo(ANALYSIS.resolve("report.md"));
        assertThat(analysis.export()).isEqualTo(ANALYSIS.resolve("export.json"));
        final AnalysisOutcome outcome = analysis.outcome();
        assertThat(outcome.configurationFile()).isEqualTo("../../../dddlens.yaml");
        assertThat(outcome.comparison()).isNull();
        assertThat(outcome.provenance().dddlensVersion()).isEqualTo("1.2.3");
        assertThat(outcome.proposal().basePackage()).isEqualTo(BASE);
        assertThat(outcome.proposal().status()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(outcome.proposal().rules()).extracting(rule -> rule.id()).containsExactly("values");
        assertThat(outcome.proposal().classes()).extracting(single -> single.type().simpleName())
            .containsExactly("PlaceOrderUseCase");
        assertThat(analysis.score()).isEqualTo(0.9);
    }

    @Test
    @DisplayName("checks the proposal like a later run: open types and findings, types in scope")
    void shouldCheckProposal() {
        shop();
        type("domain.Unknown", TypeKind.CLASS);

        final var proposal = service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT).outcome()
            .proposal();

        assertThat(proposal.open()).containsExactly(ref("domain.Unknown"));
        assertThat(proposal.findings()).isNotEmpty();
        assertThat(proposal.scopeTypeCount()).isEqualTo(4);
        assertThat(proposal.codeRoleCount()).isZero();
    }

    @Test
    @DisplayName("names the header, sections and uncertain entries in the draft")
    void shouldCommentDraft() {
        shop();

        service().analyze(input(), CONFIG, ANALYSIS, new AnalysisOptions(null, null, "de"));

        final ConfigurationDraft draft = written.get(CONFIG);
        assertThat(draft.header().getFirst()).isEqualTo("Erzeugt von dddlens 1.2.3 (Analyse, Profil: test).");
        assertThat(draft.ruleSections()).containsEntry("values", "Domäne");
        assertThat(draft.ruleComments()).containsEntry("values", "unsicher, siehe analysis-report.md");
        // the file names the profile; rules stay unless the self-check shows the profile gives the same, which the
        // model of this test cannot, as it builds without profiles
        assertThat(draft.configuration().rules()).extracting(rule -> rule.id()).contains("values");
        assertThat(draft.configuration().conventions().profile()).isEqualTo("test");
    }

    @Test
    @DisplayName("compares with an existing configuration and writes the proposal next to the report")
    void shouldCompareWithExistingConfiguration() {
        shop();
        existingFiles.put(CONFIG, "hand-written");
        existingConfiguration = new DddlensConfiguration(1, BASE, new DddlensConfiguration.ScopeConfig(
            List.of("domain..", "application.."), null, null), null, null, List.of(), List.of(
                new DddlensConfiguration.ClassConfig("domain.Money", List.of(Role.VALUE_OBJECT), null, null, null,
                    null, null, null, null, null, false, false)), null, null, null);

        final AnalysisService.Analysis analysis = service().analyze(input(), CONFIG, ANALYSIS,
            AnalysisOptions.DEFAULT);

        assertThat(written).containsOnlyKeys(ANALYSIS.resolve("dddlens.proposed.yaml"));
        assertThat(analysis.configurationWritten()).isNull();
        assertThat(analysis.outcome().proposalFile()).isEqualTo("dddlens.proposed.yaml");
        assertThat(analysis.outcome().comparison().population()).isEqualTo(3);
        assertThat(analysis.outcome().comparison().deviations()).extracting(deviation -> deviation.type()
            .simpleName()).containsExactly("PlaceOrderUseCase", "Address");
        assertThat(removed).isEmpty();
    }

    @Test
    @DisplayName("names why an invalid existing configuration could not be compared")
    void shouldReportInvalidExistingConfiguration() {
        shop();
        existingFiles.put(CONFIG, "broken");

        final AnalysisOutcome outcome = service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT)
            .outcome();

        assertThat(outcome.comparison()).isNull();
        assertThat(outcome.existingProblem()).contains("broken");
        assertThat(written).containsOnlyKeys(ANALYSIS.resolve("dddlens.proposed.yaml"));
    }

    @Test
    @DisplayName("writes the proposal next to the report if the configuration appeared in the meantime")
    void shouldNeverOverwriteConfigurationThatAppeared() {
        shop();
        fileAppears = true;

        final AnalysisService.Analysis analysis = service().analyze(input(), CONFIG, ANALYSIS,
            AnalysisOptions.DEFAULT);

        assertThat(analysis.proposalFile()).isEqualTo(ANALYSIS.resolve("dddlens.proposed.yaml"));
        assertThat(analysis.configurationWritten()).isNull();
        assertThat(analysis.outcome().existingProblem()).contains("exists");
    }

    @Test
    @DisplayName("takes over only candidates with high confidence in a partial proposal")
    void shouldKeepHighConfidenceInPartialProposal() {
        shop();
        score = 0.4;

        final var proposal = service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT).outcome()
            .proposal();

        assertThat(proposal.status()).isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(proposal.rules()).isEmpty();
        assertThat(proposal.classes()).extracting(single -> single.type().simpleName())
            .containsExactly("PlaceOrderUseCase");
    }

    @Test
    @DisplayName("determines the base package, takes a given one, and needs one")
    void shouldDetermineBasePackage() {
        shop();
        assertThat(service().analyze(input(), CONFIG, ANALYSIS, new AnalysisOptions(null, BASE + ".domain", null))
            .outcome().proposal().basePackage()).isEqualTo(BASE + ".domain");

        type("org.other.A", TypeKind.CLASS);
        type("org.other.B", TypeKind.CLASS);
        assertThatThrownBy(() -> service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT))
            .isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT);
                assertThat(e.getMessage()).contains("--base-package");
            });
    }

    @Test
    @DisplayName("rejects input without classes and an unknown profile with the list of profiles")
    void shouldRejectInvalidInput() {
        assertThatThrownBy(() -> service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT))
            .isInstanceOfSatisfying(DddlensException.class, e ->
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT));
        shop();
        assertThatThrownBy(() -> service().analyze(input(), CONFIG, ANALYSIS, new AnalysisOptions("onion", null,
            null))).isInstanceOfSatisfying(DddlensException.class, e -> {
                assertThat(e.code()).isEqualTo(DddlensException.INVALID_INPUT);
                assertThat(e.getMessage()).contains("test");
            });
        assertThat(service().profileNames()).containsExactly("test");
        assertThatThrownBy(() -> new AnalysisService(documentation(), file -> null, List.of(), List.of(),
            writer(), new FixedAnalysisReport("report.md"), outcome -> null, files(), (input, directory) -> List.of(), null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("proposes ignoring packages without roles and finds the schema migrations")
    void shouldProposeIgnoredPackagesAndChangelogs() {
        shop();
        type("domain.mapper.A", TypeKind.CLASS);
        type("domain.mapper.B", TypeKind.CLASS);
        type("domain.mapper.C", TypeKind.CLASS);
        foreignKeys = true;

        final var structure = service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT).outcome()
            .proposal().structure();

        assertThat(structure.ignorePackages()).singleElement().satisfies(ignored -> {
            assertThat(ignored.pattern()).isEqualTo("domain.mapper..");
            assertThat(ignored.types()).isEqualTo(3);
        });
        assertThat(structure.adapters().liquibaseChangelogs()).isEqualTo("db/changelog");
        assertThat(written.get(CONFIG).ignoreComments()).containsKey("domain.mapper..");
    }

    @Test
    @DisplayName("names types in the configuration relative to the base package, nested types with a dot")
    void shouldNameTypesRelatively() {
        assertThat(AnalysisService.name(BASE, ref("domain.Order"))).isEqualTo("domain.Order");
        assertThat(AnalysisService.name(BASE, TypeRef.of(BASE + ".domain.Order$Line"))).isEqualTo(
            "domain.Order.Line");
        assertThat(AnalysisService.name(BASE, TypeRef.of(BASE + ".Root"))).isEqualTo("Root");
        assertThat(AnalysisService.name(BASE, TypeRef.of("org.other.Type"))).isEqualTo("org.other.Type");
    }

    @Test
    @DisplayName("proposes all parts in a fresh analysis, also with HTTP classes outside the adapter packages")
    void shouldProposeAllPartitionsWithResourcesOutsideTheAdapters() {
        subjects();

        service().analyze(input(), CONFIG, ANALYSIS, AnalysisOptions.DEFAULT);

        final ConfigurationDraft draft = written.get(CONFIG);
        // the package outside the layers is the profile's proposal (tested with the profiles); the parts must stay
        assertThat(draft.partitions()).extracting(PartitionProposal::name).containsExactly("billing", "orders");
    }

    @Test
    @DisplayName("leaves the parts out of the proposal when the existing configuration declares parts")
    void shouldLeavePartitionsOutOfTheProposalWhenDeclared() {
        subjects();
        existingFiles.put(CONFIG, "hand-written");
        existingConfiguration = new DddlensConfiguration(1, BASE, new DddlensConfiguration.ScopeConfig(
            List.of("orders..", "billing..", "web.."), null, null), null, null, List.of(), List.of(), null, null,
            null).withPartitions(new PartitionsConfig(null, List.of(new PartitionsConfig.PartitionConfig("orders",
                null, false, null, null, List.of("orders.."), null, null, null, null),
                new PartitionsConfig.PartitionConfig("billing", null, false, null, null, List.of("billing.."), null,
                    null, null, null)), null, null, false));

        final AnalysisService.Analysis analysis = service().analyze(input(), CONFIG, ANALYSIS,
            AnalysisOptions.DEFAULT);

        assertThat(written.get(ANALYSIS.resolve("dddlens.proposed.yaml")).partitions()).isEmpty();
        assertThat(analysis.outcome().proposal().partitions()).extracting(PartitionProposal::name)
            .containsExactly("billing", "orders");
    }

    /** Two subjects with layers of their own and a REST class outside the adapter packages of the profile. */
    private void subjects() {
        type("orders.domain.Order", TypeKind.CLASS);
        type("orders.application.PlaceOrder", TypeKind.INTERFACE);
        type("billing.domain.Invoice", TypeKind.CLASS);
        type("billing.application.SendInvoice", TypeKind.INTERFACE);
        type("web.OrderController", TypeKind.CLASS);
        structure = new StructureProposal(List.of("orders..", "billing..", "web.."), null, false,
            new AdapterStructure(null, "web..", null, null, null));
    }

    private void shop() {
        type("domain.Money", TypeKind.RECORD);
        type("domain.Address", TypeKind.RECORD);
        type("application.port.in.PlaceOrderUseCase", TypeKind.INTERFACE);
        candidates.add(RoleCandidate.of(ref("domain.Money"), List.of(Role.VALUE_OBJECT), null, List.of(PACKAGE)));
        candidates.add(RoleCandidate.of(ref("domain.Address"), List.of(Role.VALUE_OBJECT), null, List.of(PACKAGE)));
        candidates.add(RoleCandidate.of(ref("application.port.in.PlaceOrderUseCase"),
            List.of(Role.APPLICATION_SERVICE, Role.PRIMARY_PORT), null, List.of(PACKAGE, SIGNATURE)));
    }

    private void type(final String name, final TypeKind kind) {
        final TypeRef type = name.startsWith("org.") ? TypeRef.of(name) : ref(name);
        types.put(type, TypeInfo.of(type, kind));
    }

    private static TypeRef ref(final String name) {
        return TypeRef.of(BASE + "." + name);
    }

    private static AnalysisInput input() {
        return new AnalysisInput(List.of(Path.of("classes")), List.of()).withApplication("shop", "1.0");
    }

    private AnalysisService service() {
        final ArchitectureProfilePort profile = new ArchitectureProfilePort() {
            @Override
            public String name() {
                return "test";
            }

            @Override
            public ProfileAssessment assess(final TypeFacts facts) {
                return new ProfileAssessment("test", score, List.of(new ProfileCharacteristic("ports", true, true,
                    "")));
            }

            @Override
            public ProfileProposal propose(final TypeFacts facts) {
                return new ProfileProposal(candidates, structure != null ? structure : new StructureProposal(
                    List.of("domain..", "application.."), null, false, new AdapterStructure(null, null,
                        "adapter.out..", null, null)));
            }
        };
        return new AnalysisService(documentation(), file -> {
            if (existingConfiguration == null) {
                throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "broken configuration");
            }
            return existingConfiguration;
        }, List.of(codeSource()), List.of(profile), writer(), new FixedAnalysisReport("report.md"),
            outcome -> new Document("export.json", "{}"), files(),
            (input, directory) -> foreignKeys ? List.of(new ForeignKey("a", "b", "c", "d", "e")) : List.of(), "1.2.3");
    }

    private DocumentationService documentation() {
        return new DocumentationService(file -> {
            throw new IllegalStateException("not used");
        }, input -> new TypeInventory(types), new ModelAssemblyService(List.of(configurationSource())),
            new AdapterModelService((model, configuration, input) -> AdapterModel.empty(),
                (input, directory) -> List.of()), new de.kimmlingen.dddlens.application.testsupport.RenderingFixture()
                .service(), (model, environment) -> null, (model, environment) -> null,
            (directory, diagrams, docs, obsolete, environment) -> List.of());
    }

    private ConfigurationWriterPort writer() {
        return new ConfigurationWriterPort() {
            @Override
            public void write(final ConfigurationDraft draft, final Path file) {
                if (fileAppears && file.equals(CONFIG)) {
                    throw new DddlensException(DddlensException.FILE_EXISTS, "Configuration exists already");
                }
                written.put(file, draft);
            }

            @Override
            public void removeProposal(final Path file) {
                removed.add(file);
            }
        };
    }

    private TextFilePort files() {
        return new TextFilePort() {
            @Override
            public Optional<String> read(final Path file) {
                return Optional.ofNullable(existingFiles.get(file));
            }

            @Override
            public List<Path> write(final Path directory, final List<Document> docs) {
                documents.addAll(docs);
                return docs.stream().map(document -> directory.resolve(document.fileName())).toList();
            }
        };
    }

    /** A role source of the code that finds nothing. */
    private static RoleSourcePort codeSource() {
        return new RoleSourcePort() {
            @Override
            public RoleSourceKind kind() {
                return RoleSourceKind.CODE_MARKER_DLC;
            }

            @Override
            public RoleSourceResult contribute(final SourceContext context) {
                return new RoleSourceResult(List.of(), List.of());
            }
        };
    }

    /** Applies single assignments and rules (package and kind) like the YAML role source, in short. */
    private static RoleSourcePort configurationSource() {
        return new RoleSourcePort() {
            @Override
            public RoleSourceKind kind() {
                return RoleSourceKind.YAML_CLASS;
            }

            @Override
            public RoleSourceResult contribute(final SourceContext context) {
                final DddlensConfiguration configuration = context.configuration();
                final List<RoleAssignment> assignments = new ArrayList<>();
                configuration.classes().forEach(entry -> entry.roles().forEach(role -> assignments.add(
                    RoleAssignment.of(configuration.resolveType(entry.className(), context.inventory().refs()), role,
                        RoleSource.of(RoleSourceKind.YAML_CLASS, entry.className())))));
                configuration.rules().forEach(rule -> {
                    final PackagePattern pattern = PackagePattern.relativeTo(configuration.basePackage(),
                        rule.pattern());
                    context.inventory().types().values().stream()
                        .filter(info -> pattern.matches(info.type().packageName()))
                        .filter(info -> rule.kind() == null || rule.kind() == info.kind())
                        .forEach(info -> rule.roles().forEach(role -> assignments.add(RoleAssignment.of(info.type(),
                            role, new RoleSource(RoleSourceKind.YAML_RULE, rule.id(), rule.priority())))));
                });
                return new RoleSourceResult(assignments, List.of());
            }
        };
    }
}
