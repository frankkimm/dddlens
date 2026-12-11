package de.kimmlingen.dddlens.application.testsupport;

import de.kimmlingen.dddlens.application.adaptermodel.service.AdapterModelService;
import de.kimmlingen.dddlens.application.analysis.model.ConfigurationDraft;
import de.kimmlingen.dddlens.application.analysis.port.out.ArchitectureProfilePort;
import de.kimmlingen.dddlens.application.analysis.port.out.ConfigurationWriterPort;
import de.kimmlingen.dddlens.application.analysis.service.AnalysisService;
import de.kimmlingen.dddlens.application.comparison.port.out.TextFilePort;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.service.ModelAssemblyService;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.analysis.Evidence;
import de.kimmlingen.dddlens.domain.analysis.EvidenceKind;
import de.kimmlingen.dddlens.domain.analysis.ProfileAssessment;
import de.kimmlingen.dddlens.domain.analysis.ProfileProposal;
import de.kimmlingen.dddlens.domain.analysis.RoleCandidate;
import de.kimmlingen.dddlens.domain.analysis.StructureProposal;
import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.role.Role;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An analysis flow with ports that keep everything in memory: one profile {@value #PROFILE} that proposes values
 * for the records of a small domain, a writer and a file port that record what they write.
 */
public final class AnalysisFixture {

    /** Name of the only profile. */
    public static final String PROFILE = "test";

    /** Base package of the analysed types. */
    public static final String BASE = "com.example.shop";

    private final Map<Path, ConfigurationDraft> written = new ConcurrentHashMap<>();
    private final Map<Path, String> existing = new ConcurrentHashMap<>();
    private final List<Path> documents = new ArrayList<>();
    private double score = 0.9;

    /**
     * Files the writer wrote, by path.
     *
     * @return the written drafts
     */
    public Map<Path, ConfigurationDraft> written() {
        return written;
    }

    /**
     * Report and export files written.
     *
     * @return the paths
     */
    public List<Path> documents() {
        return documents;
    }

    /**
     * Lets a configuration exist.
     *
     * @param file the configuration
     * @return this fixture
     */
    public AnalysisFixture existing(final Path file) {
        existing.put(file, "hand-written");
        return this;
    }

    /**
     * Sets the score of the profile.
     *
     * @param newScore the score
     * @return this fixture
     */
    public AnalysisFixture score(final double newScore) {
        this.score = newScore;
        return this;
    }

    /**
     * Builds the analysis flow.
     *
     * @return the service
     */
    public AnalysisService service() {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        for (final String name : List.of("domain.Money", "domain.Address")) {
            final TypeRef type = TypeRef.of(BASE + "." + name);
            types.put(type, TypeInfo.of(type, TypeKind.RECORD));
        }
        final DocumentationService documentation = new DocumentationService(file -> {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "not readable");
        }, input -> new TypeInventory(types), new ModelAssemblyService(List.of()), new AdapterModelService(
            (model, configuration, input) -> AdapterModel.empty(), (input, directory) -> List.of()),
            new RenderingFixture().service(), (model, environment) -> null, (model, environment) -> null,
            (directory, diagrams, docs, obsolete, environment) -> List.of());
        final ArchitectureProfilePort profile = new ArchitectureProfilePort() {
            @Override
            public String name() {
                return PROFILE;
            }

            @Override
            public ProfileAssessment assess(final TypeFacts facts) {
                return new ProfileAssessment(PROFILE, score, null);
            }

            @Override
            public ProfileProposal propose(final TypeFacts facts) {
                return new ProfileProposal(facts.types().keySet().stream().map(type -> RoleCandidate.of(type,
                    List.of(Role.VALUE_OBJECT), null, List.of(Evidence.of(EvidenceKind.PACKAGE, "domain.."),
                        Evidence.of(EvidenceKind.SIGNATURE, "test"))))
                    .toList(), new StructureProposal(List.of("domain.."), null, false, null));
            }
        };
        final ConfigurationWriterPort writer = new ConfigurationWriterPort() {
            @Override
            public void write(final ConfigurationDraft draft, final Path file) {
                written.put(file, draft);
            }

            @Override
            public void removeProposal(final Path file) {
                written.remove(file);
            }
        };
        final TextFilePort files = new TextFilePort() {
            @Override
            public Optional<String> read(final Path file) {
                return Optional.ofNullable(existing.get(file));
            }

            @Override
            public List<Path> write(final Path directory, final List<Document> docs) {
                final List<Path> paths = docs.stream().map(document -> directory.resolve(document.fileName()))
                    .toList();
                documents.addAll(paths);
                return paths;
            }
        };
        return new AnalysisService(documentation, file -> {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "not readable");
        }, List.of(), List.of(profile), writer, new FixedAnalysisReport("analysis-report.md"),
            outcome -> new Document("analysis.json", "{}"), files, (input, directory) -> List.of(), "1.0");
    }
}
