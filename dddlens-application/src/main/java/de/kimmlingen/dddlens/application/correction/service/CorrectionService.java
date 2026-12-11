package de.kimmlingen.dddlens.application.correction.service;

import de.kimmlingen.dddlens.application.correction.model.CorrectionCommand;
import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.port.out.ConfigurationPort;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import de.kimmlingen.dddlens.domain.correction.Correction;
import de.kimmlingen.dddlens.domain.correction.CorrectionFacts;
import de.kimmlingen.dddlens.domain.correction.CorrectionPolicy;
import de.kimmlingen.dddlens.domain.export.ExportedModel;
import de.kimmlingen.dddlens.domain.export.ExportedRole;
import de.kimmlingen.dddlens.domain.export.ExportedType;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Corrections of single types from the web UI: which corrections a type allows, what one would change in the
 * configuration and saving it. The configuration file is the only place where assignments are kept; this service
 * reads it for every request.
 */
public class CorrectionService {

    /** Comment after an entry that adopts a proposal of the analysis. */
    public static final String ADOPTED = "adopted from analysis";

    private static final Set<String> CODE_SOURCES = Set.of(RoleSourceKind.CODE_MARKER_DLC.name(),
        RoleSourceKind.JMOLECULES.name());

    private final WorkspaceSnapshotService snapshots;
    private final ConfigurationPort configurations;
    private final ConfigurationEditPort edits;
    private final AnalysisViewService analyses;
    private final CorrectionPolicy policy = new CorrectionPolicy();

    /**
     * Creates the service.
     *
     * @param snapshots      the open workspace
     * @param configurations reading of configurations
     * @param edits          changing configuration files as text
     * @param analyses       results of the analyses of this session, for proposals
     */
    public CorrectionService(final WorkspaceSnapshotService snapshots, final ConfigurationPort configurations,
            final ConfigurationEditPort edits, final AnalysisViewService analyses) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.configurations = Objects.requireNonNull(configurations, "configurations");
        this.edits = Objects.requireNonNull(edits, "edits");
        this.analyses = Objects.requireNonNull(analyses, "analyses");
    }

    /**
     * Returns what the user may do to correct the assignment of a type.
     *
     * @param application name of the application
     * @param type        qualified name of the type
     * @return the options with valid values
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application or type,
     *                          with {@link DddlensException#INVALID_CONFIGURATION} for an invalid configuration
     */
    public View.FixOptions options(final String application, final String type) {
        final LoadedApplication loaded = loaded(application);
        final Path file = configFile(loaded);
        final EditableText text = edits.read(file);
        final DddlensConfiguration configuration = configurations.load(file);
        final ExportedType exported = loaded.model().type(type)
            .orElseThrow(() -> unknown("type " + type + " of " + application));
        final CorrectionFacts facts = facts(loaded.model(), configuration, TypeRef.of(type));
        final List<View.RoleRow> roles = exported.roles().stream().map(CorrectionService::row).toList();
        final List<View.RoleRow> codeRoles = exported.roles().stream()
            .filter(role -> CODE_SOURCES.contains(role.sourceKind())).map(CorrectionService::row).toList();
        final List<String> choices = new ArrayList<>();
        for (final Role role : Role.values()) {
            if (facts.codeRoles().stream().noneMatch(code -> code.family() == role.family())) {
                choices.add(role.name());
            }
        }
        final List<View.FieldRow> fields = exported.fields().entrySet().stream()
            .map(field -> new View.FieldRow(field.getKey(), field.getValue())).toList();
        final List<ElementRef> aggregates = facts.aggregates().stream()
            .map(aggregate -> ElementRef.type(application, aggregate.qualifiedName())).toList();
        final List<String> parts = configuration.partitions().entries().stream()
            .map(part -> part.name()).toList();
        return new View.FixOptions(ElementRef.type(application, type), roles, choices, codeRoles, fields, aggregates,
            parts, facts.singleEntry(), analyses.proposal(application, type).orElse(null), file.toString(),
            text.fingerprint());
    }

    /**
     * Shows what a correction would change, or why it is not allowed.
     *
     * @param command the correction
     * @return the outcome without writing
     */
    public CorrectionResult preview(final CorrectionCommand command) {
        final Prepared prepared = prepare(command);
        if (prepared.result() != null) {
            return prepared.result();
        }
        return new CorrectionResult(prepared.text().file().toString(), prepared.text().fingerprint(), null, null,
            CorrectionResult.excerpt(prepared.text().text(), prepared.changed()), false);
    }

    /**
     * Saves a correction while the file still has the content the user saw.
     *
     * @param command the correction with the fingerprint
     * @return the outcome, with the new fingerprint if saved
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since
     */
    public CorrectionResult save(final CorrectionCommand command) {
        final Prepared prepared = prepare(command);
        if (prepared.result() != null) {
            return prepared.result();
        }
        final String fingerprint = command.fingerprint() == null ? prepared.text().fingerprint()
            : command.fingerprint();
        final EditableText written = edits.write(prepared.text().file(), fingerprint, prepared.changed());
        return new CorrectionResult(written.file().toString(), written.fingerprint(), null, null,
            CorrectionResult.excerpt(prepared.text().text(), prepared.changed()), true);
    }

    private Prepared prepare(final CorrectionCommand command) {
        final LoadedApplication loaded = loaded(command.application());
        final Path file = configFile(loaded);
        final EditableText text = edits.read(file);
        final DddlensConfiguration configuration = configurations.load(file);
        final TypeRef type = TypeRef.of(command.type());
        final List<Role> roles = new ArrayList<>();
        for (final String name : command.roles()) {
            final Optional<Role> role = Role.parse(name);
            if (role.isEmpty()) {
                return rejected(text, "UNKNOWN_ROLE", "role");
            }
            roles.add(role.get());
        }
        final Correction correction = switch (command.kind()) {
            case ASSIGN_ROLE -> new Correction.AssignRole(type, roles, new TreeMap<>(command.details()));
            case EXCLUDE -> new Correction.Exclude(type);
            case ASSIGN_PART -> new Correction.AssignPart(type, command.part() == null ? "" : command.part());
            case REMOVE_ENTRY -> new Correction.RemoveAssignment(type);
        };
        final CorrectionPolicy.Decision decision = policy.decide(correction, facts(loaded.model(), configuration,
            type));
        if (!decision.accepted()) {
            return rejected(text, decision.rejection().code().name(), decision.rejection().field());
        }
        ConfigurationChange change = decision.change();
        if (command.adopted() && change instanceof ConfigurationChange.UpsertClassEntry upsert) {
            change = upsert.withComment(ADOPTED);
        }
        return new Prepared(text, edits.edit(text, change), null);
    }

    /**
     * Collects what the policy needs about a type from the model export and the configuration as it is now.
     */
    private static CorrectionFacts facts(final ExportedModel model, final DddlensConfiguration configuration,
            final TypeRef type) {
        final Optional<ExportedType> exported = model.type(type.qualifiedName());
        final Set<TypeRef> known = new TreeSet<>();
        final TreeSet<TypeRef> identities = new TreeSet<>();
        final TreeSet<TypeRef> aggregates = new TreeSet<>();
        for (final ExportedType candidate : model.types()) {
            final TypeRef ref = TypeRef.of(candidate.name());
            known.add(ref);
            if (candidate.hasRole(Role.IDENTITY.name())) {
                identities.add(ref);
            }
            if (candidate.hasRole(Role.AGGREGATE_ROOT.name())) {
                aggregates.add(ref);
            }
        }
        final List<Role> codeRoles = exported.map(found -> found.roles().stream()
            .filter(role -> CODE_SOURCES.contains(role.sourceKind())).map(ExportedRole::role).map(Role::parse)
            .flatMap(Optional::stream).toList()).orElse(List.of());
        final boolean entry = configuration.classes().stream()
            .anyMatch(single -> configuration.resolveType(single.className(), known).equals(type));
        final SortedMap<String, TypeRef> fields = new TreeMap<>();
        exported.ifPresent(found -> found.fields().forEach((name, fieldType) -> fields.put(name,
            TypeRef.of(fieldType))));
        final Set<String> parts = new LinkedHashSet<>();
        configuration.partitions().entries().forEach(part -> parts.add(part.name()));
        final List<Role> conventionRoles = exported.map(found -> found.roles().stream()
            .filter(role -> RoleSourceKind.CONVENTION.name().equals(role.sourceKind())).map(ExportedRole::role)
            .map(Role::parse).flatMap(Optional::stream).toList()).orElse(List.of());
        return new CorrectionFacts(type, exported.isPresent(), codeRoles, entry, fields, identities, aggregates, parts,
            conventionRoles);
    }

    private static View.RoleRow row(final ExportedRole role) {
        return new View.RoleRow(role.family(), role.role(), role.sourceKind(), role.sourceRef(), role.details(),
            role.overruled());
    }

    private LoadedApplication loaded(final String application) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final LoadedApplication loaded = snapshot.application(application)
            .orElseThrow(() -> unknown("application " + application));
        if (loaded.model() == null) {
            throw unknown("model export of " + application);
        }
        return loaded;
    }

    private static Path configFile(final LoadedApplication loaded) {
        final Path file = loaded.application().configFile();
        if (file == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + loaded.name()
                + " has no configuration file to correct.");
        }
        return file;
    }

    private static Prepared rejected(final EditableText text, final String code, final String field) {
        return new Prepared(text, null, new CorrectionResult(text.file().toString(), text.fingerprint(), code, field,
            List.of(), false));
    }

    private static DddlensException unknown(final String what) {
        return new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown " + what);
    }

    /**
     * A correction prepared for preview or saving.
     *
     * @param text    the configuration as read
     * @param changed the changed content; {@code null} if rejected
     * @param result  the rejection; {@code null} if allowed
     */
    private record Prepared(EditableText text, String changed, CorrectionResult result) {
    }
}
