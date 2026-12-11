package de.kimmlingen.dddlens.application.correction.service;

import de.kimmlingen.dddlens.application.correction.model.AccessCommand;
import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.service.UseCaseViewsService;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.exploration.model.view.CorrectionResult;
import de.kimmlingen.dddlens.application.exploration.model.view.ElementRef;
import de.kimmlingen.dddlens.application.exploration.model.view.View;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot;
import de.kimmlingen.dddlens.application.exploration.model.view.WorkspaceSnapshot.LoadedApplication;
import de.kimmlingen.dddlens.application.exploration.service.WorkspaceSnapshotService;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.correction.AccessPolicy;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import de.kimmlingen.dddlens.domain.correction.CorrectionPolicy;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AccessKind;
import de.kimmlingen.dddlens.domain.usecase.AccessOverride;
import de.kimmlingen.dddlens.domain.usecase.ConfiguredAccess;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.EndpointKind;
import de.kimmlingen.dddlens.domain.usecase.RimFacts;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Setting the access of port methods to tables from the use case view of the web UI: through which port methods a use
 * case reaches a table, what setting an access would change in the configuration and saving it. The use case is
 * followed as for its view, on the model built from the types read once per application, so the model export stays
 * as it is.
 */
public class AccessCorrectionService {

    private static final String METHOD = "METHOD";

    private static final String TABLE = "TABLE";

    private final WorkspaceSnapshotService snapshots;
    private final ConfigurationEditPort edits;
    private final RulesService rules;
    private final UseCaseViewsService useCaseViews;
    private final AccessPolicy policy = new AccessPolicy();

    /**
     * Creates the service.
     *
     * @param snapshots    the open workspace
     * @param edits        changing configuration files as text
     * @param rules        the model of an application from the types read once
     * @param useCaseViews following a use case as for its view
     */
    public AccessCorrectionService(final WorkspaceSnapshotService snapshots, final ConfigurationEditPort edits,
            final RulesService rules, final UseCaseViewsService useCaseViews) {
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots");
        this.edits = Objects.requireNonNull(edits, "edits");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.useCaseViews = Objects.requireNonNull(useCaseViews, "useCaseViews");
    }

    /**
     * Returns the port methods through which a use case reaches a table, with their access to it.
     *
     * @param application name of the application
     * @param useCase     qualified name of the entry of the use case
     * @param table       name of the table
     * @return the methods with the fingerprint of the configuration
     * @throws DddlensException with {@link DddlensException#UNKNOWN_REFERENCE} for an unknown application, with
     *                          {@link DddlensException#INVALID_CONFIGURATION} for an invalid configuration
     */
    public View.AccessOptions options(final String application, final String useCase, final String table) {
        final Context context = context(application, useCase);
        final List<View.AccessMethod> methods = new ArrayList<>();
        for (final Map.Entry<String, List<RimFacts.PortStep>> group : reaching(context.methods().reached(), table)
                .entrySet()) {
            final RimFacts.PortStep first = group.getValue().getFirst();
            final AccessOverride existing = existing(context, first.port(), first.method());
            final ConfiguredAccess configured = existing == null ? null : existing.accessTo(table);
            final String scope = existing == null ? null : existing.tables().containsKey(table) ? TABLE
                : existing.access() != null ? METHOD : null;
            final Set<String> tables = tables(context.methods().all(), first.port(), first.method());
            final CorrectionPolicy.Decision decision = policy.decide("write", new AccessPolicy.Facts(group.getKey(),
                table, true, tables, existing));
            final String target = ((ConfigurationChange.SetAccess) decision.change()).table() == null ? METHOD
                : TABLE;
            methods.add(new View.AccessMethod(group.getKey(), ElementRef.type(application,
                first.port().qualifiedName()), first.method(), group.getValue().stream().map(RimFacts.PortStep::adapter)
                    .distinct().sorted().map(adapter -> ElementRef.type(application, adapter.qualifiedName()))
                    .toList(), derived(group.getValue(), table).name(), configured == null ? null
                        : configured.name().toLowerCase(Locale.ROOT), scope, target, List.copyOf(tables)));
        }
        return new View.AccessOptions(ElementRef.useCase(application, useCase), table, methods,
            context.text().file().toString(), context.text().fingerprint());
    }

    /**
     * Shows what setting the access would change, or why it is not allowed.
     *
     * @param command the setting
     * @return the outcome without writing
     */
    public CorrectionResult preview(final AccessCommand command) {
        final Prepared prepared = prepare(command);
        if (prepared.result() != null) {
            return prepared.result();
        }
        return new CorrectionResult(prepared.text().file().toString(), prepared.text().fingerprint(), null, null,
            CorrectionResult.excerpt(prepared.text().text(), prepared.changed()), false);
    }

    /**
     * Saves the setting while the file still has the content the user saw.
     *
     * @param command the setting with the fingerprint
     * @return the outcome, with the new fingerprint if saved
     * @throws DddlensException with {@link DddlensException#FILE_CHANGED} if the file changed since
     */
    public CorrectionResult save(final AccessCommand command) {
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

    private Prepared prepare(final AccessCommand command) {
        final Context context = context(command.application(), command.useCase());
        final List<RimFacts.PortStep> group = reaching(context.methods().reached(), command.table())
            .get(command.method());
        final TypeRef port = group == null ? null : group.getFirst().port();
        final String name = group == null ? null : group.getFirst().method();
        final AccessOverride existing = group == null ? null : existing(context, port, name);
        final Set<String> tables = group == null ? Set.of() : tables(context.methods().all(), port, name);
        final CorrectionPolicy.Decision decision = policy.decide(command.access(), new AccessPolicy.Facts(
            command.method(), command.table(), group != null, tables, existing));
        if (!decision.accepted()) {
            return new Prepared(context.text(), null, new CorrectionResult(context.text().file().toString(),
                context.text().fingerprint(), decision.rejection().code().name(), decision.rejection().field(),
                List.of(), false));
        }
        return new Prepared(context.text(), edits.edit(context.text(), decision.change()), null);
    }

    /**
     * Reads the configuration and follows the use case on the model built with it.
     */
    private Context context(final String application, final String useCase) {
        final WorkspaceSnapshot snapshot = snapshots.current().orElseThrow(() -> new DddlensException(
            DddlensException.INVALID_WORKSPACE, "No workspace is open"));
        final LoadedApplication loaded = snapshot.application(application).orElseThrow(() -> new DddlensException(
            DddlensException.UNKNOWN_REFERENCE, "Unknown application " + application));
        final Path file = loaded.application().configFile();
        if (file == null) {
            throw new DddlensException(DddlensException.INVALID_INPUT, "The application " + application
                + " has no configuration file to correct.");
        }
        final EditableText text = edits.read(file);
        final DddlensConfiguration configuration = edits.configuration(file, text.text());
        final RulesService.Analysed analysed = rules.analysed(application, configuration);
        final TypeRef entry = TypeRef.of(useCase);
        if (!analysed.model().types().containsKey(entry)) {
            throw new DddlensException(DddlensException.UNKNOWN_REFERENCE, "Unknown use case " + useCase + " of "
                + application);
        }
        // The code of the adapters is read from the input; nothing is written to the directory of woven copies.
        final RenderingEnvironment environment = new RenderingEnvironment(configuration, analysed.input(),
            file.toAbsolutePath().getParent());
        return new Context(text, useCaseViews.portMethods(analysed.model(), environment, entry));
    }

    /**
     * The steps reaching a table, grouped by port method in the form {@code Type.method}, sorted.
     */
    private static Map<String, List<RimFacts.PortStep>> reaching(final List<RimFacts.PortStep> steps,
            final String table) {
        final Map<String, List<RimFacts.PortStep>> groups = new LinkedHashMap<>();
        steps.stream().filter(step -> reaches(step, table))
            .sorted((first, second) -> key(first).compareTo(key(second)))
            .forEach(step -> groups.computeIfAbsent(key(step), key -> new ArrayList<>()).add(step));
        return groups;
    }

    private static boolean reaches(final RimFacts.PortStep step, final String table) {
        return step.endpoints().stream().anyMatch(endpoint -> endpoint.kind() == EndpointKind.TABLE
            && endpoint.name().equals(table));
    }

    private static String key(final RimFacts.PortStep step) {
        return step.port().qualifiedName() + "." + step.method();
    }

    private static Set<String> tables(final List<RimFacts.PortStep> steps, final TypeRef port, final String method) {
        final Set<String> tables = new TreeSet<>();
        steps.stream().filter(step -> step.port().equals(port) && step.method().equals(method))
            .flatMap(step -> step.endpoints().stream()).filter(endpoint -> endpoint.kind() == EndpointKind.TABLE)
            .map(Endpoint::name).forEach(tables::add);
        return tables;
    }

    private static AccessKind derived(final List<RimFacts.PortStep> steps, final String table) {
        final Set<AccessKind> kinds = new LinkedHashSet<>();
        steps.forEach(step -> step.endpoints().stream().filter(endpoint -> endpoint.kind() == EndpointKind.TABLE
            && endpoint.name().equals(table)).map(Endpoint::access).forEach(kinds::add));
        return kinds.contains(AccessKind.WRITE) ? AccessKind.WRITE : AccessKind.READ;
    }

    private static AccessOverride existing(final Context context, final TypeRef port, final String method) {
        return context.methods().overrides().stream()
            .filter(override -> override.port().equals(port) && override.method().equals(method))
            .findFirst().orElse(null);
    }

    /**
     * The configuration as read and the port methods of the use case.
     *
     * @param text    the configuration
     * @param methods the port methods
     */
    private record Context(EditableText text, UseCaseViewsService.PortMethods methods) {
    }

    /**
     * A setting prepared for preview or saving.
     *
     * @param text    the configuration as read
     * @param changed the changed content; {@code null} if rejected
     * @param result  the rejection; {@code null} if allowed
     */
    private record Prepared(EditableText text, String changed, CorrectionResult result) {
    }
}
