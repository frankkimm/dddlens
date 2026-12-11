package de.kimmlingen.dddlens.application.correction.service;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.model.RuleCommand;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.RuleChangeResult;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.BuiltModel;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.workspace.model.RunOptions;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.Preparation;
import de.kimmlingen.dddlens.application.workspace.service.WorkspacePreparationService.PreparationProgress;
import de.kimmlingen.dddlens.domain.analysis.ModulePartitionRule;
import de.kimmlingen.dddlens.domain.analysis.PartitionProposal;
import de.kimmlingen.dddlens.domain.context.PartitionAssignmentService;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEffect;
import de.kimmlingen.dddlens.domain.convention.ConventionReport;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.convention.RedundantEntry;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import de.kimmlingen.dddlens.domain.correction.CorrectionPolicy;
import de.kimmlingen.dddlens.domain.correction.PartSpec;
import de.kimmlingen.dddlens.domain.correction.RuleChange;
import de.kimmlingen.dddlens.domain.correction.RuleImpact;
import de.kimmlingen.dddlens.domain.correction.RulePolicy;
import de.kimmlingen.dddlens.domain.correction.RuleSpec;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Pattern rules and parts of an application from the web UI: the configuration with how each rule takes effect, the
 * preview of a change and saving it. Both states of a preview are built with the role resolution of a run, from the
 * types read once per application and kept until its outputs change.
 */
public class RulesService {

    private static final RunOptions WITHOUT_BUILD = new RunOptions(true, false, null, null);

    private static final Map<String, TypeKind> KINDS = Map.of("class", TypeKind.CLASS, "abstract",
        TypeKind.ABSTRACT_CLASS, "interface", TypeKind.INTERFACE, "record", TypeKind.RECORD, "enum", TypeKind.ENUM,
        "annotation", TypeKind.ANNOTATION);

    private final WorkspaceSnapshotService snapshots;
    private final WorkspacePreparationService preparation;
    private final DocumentationService documentation;
    private final ConfigurationEditPort edits;
    private final RulePolicy policy = new RulePolicy();
    private final RuleImpact impact = new RuleImpact();
    /** Most models kept, built for the configuration texts asked for last. */
    private static final int MODELS = 4;

    private final Map<String, Bench> benches = new ConcurrentHashMap<>();
    /** One lock per application, so that reading the types of one does not keep the others waiting. */
    private final Map<String, Object> locks = new ConcurrentHashMap<>();
    /** The models built last, per application and configuration text, for the types they were built from. */
    private final Map<String, Built> models = new LinkedHashMap<>(MODELS, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<String, Built> eldest) {
            return size() > MODELS;
        }
    };

    /**
     * Creates the service.
     *
     * @param snapshots     the open workspace
     * @param preparation   resolution of an application without build
     * @param documentation building the model as a run does
     * @param edits         changing configuration files as text
     */
    public RulesService(final WorkspaceSnapshotService snapshots, final WorkspacePreparationService preparation,
            final DocumentationService documentation, final ConfigurationEditPort edits) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.preparation = Objects.requireNonNull(preparation, "preparation");
        this.documentation = Objects.requireNonNull(documentation, "documentation");
        this.edits = Objects.requireNonNull(edits, "edits");
    }

    /**
     * Reads the types of all applications of the open workspace one after the other in the background, so that the
     * first opening of the rules of an application does not wait for it. An application that cannot be prepared is
     * left alone; its first opening reports why.
     *
     * @return the background work, so that a caller can wait for it; already done if no workspace is open
     */
    public Thread prepareInBackground() {
        final List<LoadedApplication> applications = snapshots.current().map(WorkspaceSnapshot::withModel)
            .orElse(List.of());
        return Thread.ofVirtual().name("dddlens-rules-preparation").start(() -> {
            for (final LoadedApplication loaded : applications) {
                try {
                    bench(loaded);
                } catch (final RuntimeException e) {
                    // reported when the user opens the rules of this application
                }
            }
        });
    }

    /**
     * Returns rules, single assignments and parts of an application with how many types each takes.
     *
     * @param application name of the application
     * @return the configuration view
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_CONFIGURATION} for an invalid configuration
     */
    public View.Configuration configuration(final String application) {
        final LoadedApplication loaded = loaded(application);
        final Path file = configFile(loaded);
        final EditableText text = edits.read(file);
        final DddlensConfiguration configuration = edits.configuration(file, text.text());
        final ArchitectureModel model = built(loaded, text.text(), configuration).model();
        final List<View.RuleRow> rules = new ArrayList<>();
        for (int index = 0; index < configuration.rules().size(); index++) {
            final DddlensConfiguration.RuleConfig rule = configuration.rules().get(index);
            final RuleImpact.Use use = impact.use(model.roles(), rule.id());
            final List<String> marks = new ArrayList<>();
            if (use.hits() == 0) {
                marks.add("NO_HITS");
            } else if (use.shadowed()) {
                marks.add("SHADOWED");
            }
            rules.add(new View.RuleRow(index, rule.id().startsWith("rules[") ? null : rule.id(), rule.pattern(),
                kindName(rule.kind()), rule.nameSuffix(), rule.supertype(), names(rule.roles()), rule.priority(),
                rule.query(), rule.ignore(), use.hits(), use.effective(), marks));
        }
        final List<View.EntryRow> entries = configuration.classes().stream()
            .map(entry -> new View.EntryRow(ElementRef.type(application, configuration.resolveType(entry.className(),
                model.types().keySet()).qualifiedName()), names(entry.roles()), entry.ignore())).toList();
        final Set<String> related = related(configuration);
        final List<View.PartConfig> parts = configuration.partitions().entries().stream()
            .map(part -> new View.PartConfig(part.name(), part.description(), part.packages(), part.aggregates(),
                part.classes(), part.modules(), model.partitioning().assignments().typesOf(part.name()).size(),
                related.contains(part.name()))).toList();
        return new View.Configuration(ElementRef.application(application), file.toString(), text.fingerprint(),
            configuration.partitions().entries().isEmpty() ? null : configuration.partitions().kind().fileName(),
            rules, entries, parts, moduleProposals(model, configuration));
    }

    /**
     * Returns what holds in a run of an application besides its file: the conventions with switch and effect, the
     * entries they add and the entries of the file they cover.
     *
     * @param application name of the application
     * @return the effective configuration
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_CONFIGURATION} for an invalid configuration
     */
    public View.EffectiveConfiguration effective(final String application) {
        final LoadedApplication loaded = loaded(application);
        final Path file = configFile(loaded);
        final EditableText text = edits.read(file);
        final DddlensConfiguration configuration = edits.configuration(file, text.text());
        final BuiltModel built = built(loaded, text.text(), configuration);
        final ConventionSettings conventions = built.configuration().conventions();
        final ConventionReport report = conventions.report();
        final List<String> fromProfile = built.model().roles().values().stream()
            .flatMap(roles -> Stream.of(roles.dddRole(), roles.hexagonalRole()).flatMap(Optional::stream)
                .map(ResolvedRole::effective).filter(role -> role.source().kind() == RoleSourceKind.CONVENTION)
                .map(role -> role.source().ref()).limit(1))
            .toList();
        final String profile = conventions.profile() != null ? conventions.profile()
            : Stream.concat(fromProfile.stream(), report.redundant().stream().map(RedundantEntry::coveredBy)
                .filter(by -> by.startsWith(Convention.PROFILE_RULES.id() + ":"))).findFirst()
                .map(ref -> ref.substring(ref.indexOf(':') + 1)).orElse(null);
        final List<View.ConventionRow> rows = Arrays.stream(Convention.values()).map(convention -> {
            final Optional<ConventionEffect> effect = report.effects().stream()
                .filter(each -> each.convention() == convention).findFirst();
            return new View.ConventionRow(convention.id(), conventions.holds(convention),
                effect.map(ConventionEffect::count).orElse(0), effect.map(ConventionEffect::examples).orElse(List.of()));
        }).toList();
        return new View.EffectiveConfiguration(ElementRef.application(application), file.toString(), text.fingerprint(),
            profile, conventions.profile() != null, fromProfile.size(), rows,
            report.added().stream().map(entry -> new View.AddedEntry(entry.convention().id(), entry.section(),
                entry.entry())).toList(),
            report.redundant().stream().map(entry -> new View.RedundantRow(entry.section(), entry.entry(),
                entry.coveredBy(), "classes".equals(entry.section()) ? configuration.resolveType(entry.entry(),
                    built.model().types().keySet()).qualifiedName() : null)).toList());
    }

    /**
     * The parts the modules propose when they are cut by subject, without those whose modules or name a declared part
     * already has; each with the number of its types that need a part.
     */
    private static List<View.ModuleProposal> moduleProposals(final ArchitectureModel model,
            final DddlensConfiguration configuration) {
        final Set<String> declaredModules = new LinkedHashSet<>();
        final Set<String> declaredNames = new LinkedHashSet<>();
        configuration.partitions().entries().forEach(part -> {
            declaredModules.addAll(part.modules());
            declaredNames.add(part.name());
        });
        final Set<TypeRef> considered = PartitionAssignmentService.considered(model);
        final List<View.ModuleProposal> proposals = new ArrayList<>();
        for (final PartitionProposal proposal : new ModulePartitionRule().propose(model.modules().cut())) {
            if (declaredNames.contains(proposal.name()) || declaredModules.containsAll(proposal.modules())) {
                continue;
            }
            final int types = (int) considered.stream().map(model.placements()::get)
                .filter(placement -> placement != null && placement.module() != null
                    && proposal.modules().contains(placement.module().name())).count();
            proposals.add(new View.ModuleProposal(proposal.name(), proposal.modules(), proposal.common(), types,
                proposal.reason()));
        }
        return proposals;
    }

    /**
     * Shows what a change of rules or parts would do, or why it is not allowed; nothing is written.
     *
     * @param command the change
     * @return the outcome
     */
    public RuleChangeResult preview(final RuleCommand command) {
        final Prepared prepared = prepare(command);
        return prepared.rejected() != null ? prepared.rejected() : prepared.result(false, null);
    }

    /**
     * Saves a change of rules or parts while the file still has the content the user saw.
     *
     * @param command the change with the fingerprint
     * @return the outcome, with the new fingerprint if saved
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since
     */
    public RuleChangeResult save(final RuleCommand command) {
        final Prepared prepared = prepare(command);
        if (prepared.rejected() != null) {
            return prepared.rejected();
        }
        final String fingerprint = command.fingerprint() == null ? prepared.text().fingerprint()
            : command.fingerprint();
        final EditableText written = edits.write(prepared.text().file(), fingerprint, prepared.changed());
        return prepared.result(true, written.fingerprint());
    }

    private Prepared prepare(final RuleCommand command) {
        final LoadedApplication loaded = loaded(command.application());
        final Path file = configFile(loaded);
        final EditableText text = edits.read(file);
        final DddlensConfiguration before = edits.configuration(file, text.text());
        final RuleChange change;
        try {
            change = change(command);
        } catch (final IllegalArgumentException e) {
            return rejected(text, "UNKNOWN_ROLE", "role");
        }
        final List<RulePolicy.Facts.Rule> rules = before.rules().stream()
            .map(rule -> new RulePolicy.Facts.Rule(rule.id(), rule.priority())).toList();
        final Set<String> parts = new LinkedHashSet<>();
        before.partitions().entries().forEach(part -> parts.add(part.name()));
        final CorrectionPolicy.Decision decision = policy.decide(change, new RulePolicy.Facts(rules, parts,
            related(before)));
        if (!decision.accepted()) {
            return rejected(text, decision.rejection().code().name(), decision.rejection().field());
        }
        ConfigurationChange configurationChange = decision.change();
        if (command.adopted() && configurationChange instanceof ConfigurationChange.InsertRule insert) {
            configurationChange = new ConfigurationChange.InsertRule(insert.position(), insert.rule(),
                CorrectionService.ADOPTED);
        }
        final String changed = edits.edit(text, configurationChange);
        final DddlensConfiguration after = edits.configuration(file, changed);
        final ArchitectureModel modelBefore = built(loaded, text.text(), before).model();
        final ArchitectureModel modelAfter = built(loaded, changed, after).model();
        final Set<String> refsBefore = new LinkedHashSet<>();
        final Set<String> refsAfter = new LinkedHashSet<>();
        switch (configurationChange) {
            case ConfigurationChange.InsertRule insert -> refsAfter.add(after.rules().get(insert.position()).id());
            case ConfigurationChange.ReplaceRule replace -> {
                refsBefore.add(before.rules().get(replace.index()).id());
                refsAfter.add(after.rules().get(replace.index()).id());
            }
            case ConfigurationChange.RemoveRule remove -> refsBefore.add(before.rules().get(remove.index()).id());
            default -> {
            }
        }
        final RuleImpact.Impact result = impact.compare(modelBefore.roles(), modelAfter.roles(), parts(modelBefore),
            parts(modelAfter), refsBefore, refsAfter);
        return new Prepared(command.application(), text, changed, result, null);
    }

    private static RuleChange change(final RuleCommand command) {
        return switch (command.kind()) {
            case ADD_RULE -> new RuleChange.AddRule(rule(command.rule()));
            case CHANGE_RULE -> new RuleChange.ChangeRule(command.index(), rule(command.rule()));
            case REMOVE_RULE -> new RuleChange.RemoveRule(command.index());
            case ADD_PART -> new RuleChange.AddPart(part(command.newPart()));
            case CHANGE_PART -> new RuleChange.ChangePart(command.part() == null ? "" : command.part(),
                part(command.newPart()));
            case REMOVE_PART -> new RuleChange.RemovePart(command.part() == null ? "" : command.part());
        };
    }

    /**
     * Turns an entered rule into the rule of the domain.
     *
     * @throws IllegalArgumentException for an unknown role or kind
     */
    private static RuleSpec rule(final RuleCommand.Rule rule) {
        if (rule == null) {
            return new RuleSpec(null, null, null, null, null, null, 0, false, false);
        }
        final List<Role> roles = new ArrayList<>();
        for (final String name : rule.roles()) {
            roles.add(Role.parse(name).orElseThrow(() -> new IllegalArgumentException("unknown role " + name)));
        }
        final TypeKind kind = rule.kind() == null || rule.kind().isBlank() ? null
            : Optional.ofNullable(KINDS.get(rule.kind().trim().toLowerCase(Locale.ROOT)))
                .orElseThrow(() -> new IllegalArgumentException("unknown kind " + rule.kind()));
        return new RuleSpec(rule.id(), rule.pattern(), kind, rule.nameSuffix(), rule.supertype(), roles,
            rule.priority(), rule.query(), rule.ignore());
    }

    private static PartSpec part(final RuleCommand.Part part) {
        return part == null ? new PartSpec(null, null, null) : new PartSpec(part.name(), part.packages(),
            part.description(), part.modules(), part.common());
    }

    /**
     * Builds the model of an application with a configuration as a run does, from the types read once and kept until
     * its outputs change, together with the input the types come from.
     *
     * @param application   name of the application
     * @param configuration the configuration
     * @return the model and its input
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_INPUT} if the input cannot be resolved
     */
    public Analysed analysed(final String application, final DddlensConfiguration configuration) {
        final LoadedApplication loaded = loaded(application);
        final Bench bench = bench(loaded);
        return new Analysed(documentation.buildModel(configuration, bench.inventory(), bench.prepared().input(),
            loaded.application().strict()).model(), bench.prepared().input());
    }

    /**
     * The model of an application built from the types read once.
     *
     * @param model the model
     * @param input class directories, archives and class path the types come from
     */
    public record Analysed(ArchitectureModel model, AnalysisInput input) {
    }

    /**
     * Builds the model of an application with a configuration as a run does, from the types read once; the same text
     * on the same types gives the model built before, so that the rules, the effective configuration and the preview
     * of a change build it once.
     */
    private BuiltModel built(final LoadedApplication loaded, final String text,
            final DddlensConfiguration configuration) {
        final Bench bench = bench(loaded);
        final String key = loaded.name() + '\n' + text;
        synchronized (models) {
            final Built kept = models.get(key);
            if (kept != null && kept.prepared() == bench.prepared()) {
                return kept.model();
            }
        }
        final BuiltModel model = documentation.buildModel(configuration, bench.inventory(), bench.prepared().input(),
            loaded.application().strict());
        synchronized (models) {
            models.put(key, new Built(bench.prepared(), model));
        }
        return model;
    }

    /**
     * Whether two preparations hold the same compiled sources: the folder of compiled sources is only reused while
     * sources, class path and settings are unchanged. Classes of the project are read anew, as a build may have
     * changed them in place.
     */
    private static boolean sameCompiledSources(final Preparation before, final Preparation now) {
        return before.input().basis().kind() == BasisKind.SOURCES && now.input().basis().kind() == BasisKind.SOURCES
            && before.input().analysisEntries().equals(now.input().analysisEntries())
            && before.input().classpath().equals(now.input().classpath());
    }

    /**
     * The types of an application, read once and kept until its outputs change. Only the same application waits for
     * them; the types of another one are read at the same time. After a run whose sources did not change, the
     * preparation gives the same compiled classes again: then the types read before and the models built from them
     * stay.
     */
    private Bench bench(final LoadedApplication loaded) {
        synchronized (locks.computeIfAbsent(loaded.name(), name -> new Object())) {
            final Bench kept = benches.get(loaded.name());
            if (kept != null && Objects.equals(kept.exported(), loaded.exported())) {
                return kept;
            }
            final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow();
            final Preparation prepared = preparation.prepare(loaded.application(), snapshot.workspace().checkouts(),
                WITHOUT_BUILD, PreparationProgress.NONE);
            if (prepared.failed()) {
                prepared.close();
                throw new DddlensException(DddlensException.INVALID_INPUT, prepared.failure().message());
            }
            if (kept != null && sameCompiledSources(kept.prepared(), prepared)) {
                prepared.close();
                final Bench same = new Bench(kept.prepared(), kept.inventory(), loaded.exported());
                benches.put(loaded.name(), same);
                return same;
            }
            if (kept != null) {
                kept.prepared().close();
                synchronized (models) {
                    models.values().removeIf(model -> model.prepared() == kept.prepared());
                }
            }
            final Bench bench = new Bench(prepared, documentation.readTypes(prepared.input()), loaded.exported());
            benches.put(loaded.name(), bench);
            return bench;
        }
    }

    private static Map<TypeRef, String> parts(final ArchitectureModel model) {
        final Map<TypeRef, String> parts = new TreeMap<>();
        if (model.partitioning().declared()) {
            model.types().keySet().forEach(type -> model.partitioning().assignments().partitionOf(type)
                .ifPresent(part -> parts.put(type, part)));
        }
        return parts;
    }

    private static Set<String> related(final DddlensConfiguration configuration) {
        final Set<String> related = new LinkedHashSet<>();
        for (final PartitionsConfig.RelationConfig relation : configuration.partitions().relations()) {
            related.add(relation.from());
            related.add(relation.to());
        }
        return related;
    }

    private static String kindName(final TypeKind kind) {
        return kind == null ? null : KINDS.entrySet().stream().filter(entry -> entry.getValue() == kind)
            .map(Map.Entry::getKey).findFirst().orElse(kind.name().toLowerCase(Locale.ROOT));
    }

    private static List<String> names(final List<Role> roles) {
        return roles.stream().map(Role::name).toList();
    }

    private LoadedApplication loaded(final String application) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        return snapshot.application(application).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown application " + application));
    }

    private static Path configFile(final LoadedApplication loaded) {
        final Path file = loaded.application().configFile();
        if (file == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + loaded.name()
                + " has no configuration file.");
        }
        return file;
    }

    private static Prepared rejected(final EditableText text, final String code, final String field) {
        return new Prepared(null, text, null, null, new RuleChangeResult(text.file().toString(), text.fingerprint(),
            code, field, null, null, null, null, false));
    }

    /**
     * The types of an application read for previews.
     *
     * @param prepared the resolved input, kept open while the types are in use
     * @param inventory the types
     * @param exported  time of the model export they belong to
     */
    private record Bench(Preparation prepared, TypeInventory inventory, Instant exported) {
    }

    /**
     * A model built for a configuration text.
     *
     * @param prepared the input of the types it was built from
     * @param model    the model with the configuration in effect
     */
    private record Built(Preparation prepared, BuiltModel model) {
    }

    /**
     * A change prepared for preview or saving.
     *
     * @param application name of the application
     * @param text        the configuration as read
     * @param changed     the changed content; {@code null} if rejected
     * @param impact      what the change does; {@code null} if rejected
     * @param rejected    the rejection; {@code null} if allowed
     */
    private record Prepared(String application, EditableText text, String changed, RuleImpact.Impact impact,
            RuleChangeResult rejected) {

        /**
         * Turns the impact into the result for the browser.
         *
         * @param saved          {@code true} if the file was written
         * @param newFingerprint fingerprint after saving; ignored if not saved
         * @return the result
         */
        RuleChangeResult result(final boolean saved, final String newFingerprint) {
            final List<ElementRef> hits = impact.hits().stream()
                .map(type -> ElementRef.type(application, type.qualifiedName())).toList();
            final List<RuleChangeResult.TypeChange> changes = impact.changed().stream()
                .map(change -> new RuleChangeResult.TypeChange(ElementRef.type(application,
                    change.type().qualifiedName()), names(change.before()), names(change.after()), change.partBefore(),
                    change.partAfter())).toList();
            final List<RuleChangeResult.NotApplied> notApplied = impact.notApplied().stream()
                .map(miss -> new RuleChangeResult.NotApplied(ElementRef.type(application,
                    miss.type().qualifiedName()), miss.reason().name(), miss.by())).toList();
            return new RuleChangeResult(text.file().toString(), saved ? newFingerprint : text.fingerprint(), null,
                null, hits, changes, notApplied, CorrectionResult.excerpt(text.text(), changed), saved);
        }
    }
}
