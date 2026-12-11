package de.kimmlingen.dddlens.application.diagrams.service;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.diagrams.port.out.AdapterDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramRenderPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModelSequenceDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.ModuleDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.UseCaseDiagramPort;
import de.kimmlingen.dddlens.application.diagrams.port.out.WovenSequenceDiagramPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.port.out.EnhancementPort;
import de.kimmlingen.dddlens.domain.diagram.Diagram;
import de.kimmlingen.dddlens.domain.diagram.DiagramSpec;
import de.kimmlingen.dddlens.domain.diagram.DisplaySettings;
import de.kimmlingen.dddlens.domain.diagram.EnhancementPlan;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.service.FailureChain;
import de.kimmlingen.dddlens.domain.usecase.OpenEnd;
import de.kimmlingen.dddlens.domain.usecase.UseCaseKinds;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Renders all diagrams of a model directly from the model; only the sequences of models with aggregates are derived
 * from woven copies of the classes. A model with error findings gets no diagram.
 */
public class DiagramRenderingService {

    private final DiagramSelectionService selection;
    private final EnhancementPort enhancementPort;
    private final WovenSequenceDiagramPort wovenSequenceDiagramPort;
    private final ModelSequenceDiagramPort modelSequenceDiagramPort;
    private final AdapterDiagramPort adapterDiagramPort;
    private final DiagramRenderPort renderPort;
    private final UseCaseViewsService useCaseViews;
    private final UseCaseDiagramPort useCaseDiagramPort;
    private final ModuleDiagramPort moduleDiagramPort;

    /**
     * Creates the service.
     *
     * @param selection                selection of the diagrams to render
     * @param enhancementPort          weaving of copies
     * @param wovenSequenceDiagramPort sequence diagrams of models with aggregates (on the woven copies)
     * @param modelSequenceDiagramPort sequence diagrams of models without aggregates (from the model)
     * @param adapterDiagramPort       adapter diagrams
     * @param renderPort               own renderers, legend and PlantUML
     */
    public DiagramRenderingService(final DiagramSelectionService selection, final EnhancementPort enhancementPort,
            final WovenSequenceDiagramPort wovenSequenceDiagramPort,
            final ModelSequenceDiagramPort modelSequenceDiagramPort, final AdapterDiagramPort adapterDiagramPort,
            final DiagramRenderPort renderPort) {
        this(selection, enhancementPort, wovenSequenceDiagramPort, modelSequenceDiagramPort, adapterDiagramPort,
            renderPort, null, null);
    }

    /**
     * Creates the service with the views of the use cases.
     *
     * @param selection                selection of the diagrams to render
     * @param enhancementPort          weaving of copies
     * @param wovenSequenceDiagramPort sequence diagrams of models with aggregates (on the woven copies)
     * @param modelSequenceDiagramPort sequence diagrams of models without aggregates (from the model)
     * @param adapterDiagramPort       adapter diagrams
     * @param renderPort               own renderers, legend and PlantUML
     * @param useCaseViews             computation of the views of the use cases; {@code null} for none
     * @param useCaseDiagramPort       diagrams of the views; {@code null} for none
     */
    public DiagramRenderingService(final DiagramSelectionService selection, final EnhancementPort enhancementPort,
            final WovenSequenceDiagramPort wovenSequenceDiagramPort,
            final ModelSequenceDiagramPort modelSequenceDiagramPort, final AdapterDiagramPort adapterDiagramPort,
            final DiagramRenderPort renderPort, final UseCaseViewsService useCaseViews,
            final UseCaseDiagramPort useCaseDiagramPort) {
        this(selection, enhancementPort, wovenSequenceDiagramPort, modelSequenceDiagramPort, adapterDiagramPort,
            renderPort, useCaseViews, useCaseDiagramPort, null);
    }

    /**
     * Creates the service with the views of the use cases and the module diagram.
     *
     * @param selection                selection of the diagrams to render
     * @param enhancementPort          weaving of copies
     * @param wovenSequenceDiagramPort sequence diagrams of models with aggregates (on the woven copies)
     * @param modelSequenceDiagramPort sequence diagrams of models without aggregates (from the model)
     * @param adapterDiagramPort       adapter diagrams
     * @param renderPort               own renderers, legend and PlantUML
     * @param useCaseViews             computation of the views of the use cases; {@code null} for none
     * @param useCaseDiagramPort       diagrams of the views; {@code null} for none
     * @param moduleDiagramPort        diagram of the Maven modules; {@code null} for none
     */
    public DiagramRenderingService(final DiagramSelectionService selection, final EnhancementPort enhancementPort,
            final WovenSequenceDiagramPort wovenSequenceDiagramPort,
            final ModelSequenceDiagramPort modelSequenceDiagramPort, final AdapterDiagramPort adapterDiagramPort,
            final DiagramRenderPort renderPort, final UseCaseViewsService useCaseViews,
            final UseCaseDiagramPort useCaseDiagramPort, final ModuleDiagramPort moduleDiagramPort) {
        this.moduleDiagramPort = moduleDiagramPort;
        this.useCaseViews = useCaseViews;
        this.useCaseDiagramPort = useCaseDiagramPort;
        this.selection = Objects.requireNonNull(selection, "selection");
        this.enhancementPort = Objects.requireNonNull(enhancementPort, "enhancementPort");
        this.wovenSequenceDiagramPort = Objects.requireNonNull(wovenSequenceDiagramPort,
            "wovenSequenceDiagramPort");
        this.modelSequenceDiagramPort = Objects.requireNonNull(modelSequenceDiagramPort,
            "modelSequenceDiagramPort");
        this.adapterDiagramPort = Objects.requireNonNull(adapterDiagramPort, "adapterDiagramPort");
        this.renderPort = Objects.requireNonNull(renderPort, "renderPort");
    }

    /**
     * Diagrams of a model and the findings raised while rendering.
     *
     * @param diagrams     completed diagrams in rendering order
     * @param findings     findings of rendering, not contained in the model
     * @param useCaseViews views of the use cases, for report and export
     */
    public record RenderingOutcome(List<Diagram> diagrams, List<Finding> findings, List<UseCaseView> useCaseViews) {

        /**
         * Copies the lists.
         *
         * @param diagrams     diagrams
         * @param findings     findings
         * @param useCaseViews views or {@code null} for none
         */
        public RenderingOutcome {
            diagrams = List.copyOf(diagrams);
            findings = List.copyOf(findings);
            useCaseViews = useCaseViews == null ? List.of() : List.copyOf(useCaseViews);
        }

        /**
         * Creates an outcome without views of the use cases.
         *
         * @param diagrams diagrams
         * @param findings findings
         */
        public RenderingOutcome(final List<Diagram> diagrams, final List<Finding> findings) {
            this(diagrams, findings, null);
        }
    }

    /**
     * Renders the diagrams selected by the configuration.
     *
     * @param model       the model
     * @param environment configuration, class input and directory of the woven classes
     * @return diagrams and findings of rendering; no diagram if the model has errors
     */
    public RenderingOutcome render(final ArchitectureModel model, final RenderingEnvironment environment) {
        if (model.hasErrors()) {
            return new RenderingOutcome(List.of(), List.of());
        }
        final DddlensConfiguration configuration = environment.configuration();
        final List<DiagramSpec> specs = selection.select(model, configuration);
        final boolean sequences = configuration.diagrams().sequences();
        final List<Diagram> diagrams = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();

        // The views decide from what each use case reaches whether it reads; the sequence diagrams choose by that.
        final UseCaseViewsService.Views computed = useCaseViews == null || useCaseDiagramPort == null
            ? new UseCaseViewsService.Views(List.of(), List.of()) : useCaseViews.viewsWithFindings(model, environment);
        final RenderingEnvironment decided = environment.withUseCaseKinds(computed.kinds());
        final boolean wovenSequences = sequences && model.hasDomainLayer();
        if (wovenSequences) {
            renderWovenSequences(model, decided, diagrams, findings);
        }
        if (sequences && !model.hasDomainLayer()) {
            diagrams.addAll(modelSequenceDiagramPort.render(model, decided));
        }
        diagrams.addAll(renderPort.render(model, specs, environment));
        if (configuration.diagrams().adapters() && configuration.adapters() != null) {
            diagrams.addAll(adapterDiagramPort.render(model, environment));
        }
        final List<UseCaseView> views = computed.views();
        findings.addAll(computed.findings());
        computed.kinds().conflicts().forEach(useCase -> findings.add(
            Finding.of(FindingCategory.USE_CASE_KIND_CONFLICT, useCase, useCase.simpleName())));
        if (!views.isEmpty()) {
            diagrams.addAll(useCaseDiagramPort.render(views, model, environment));
            findings.addAll(openEnds(views));
            findings.addAll(environment.withUseCaseViews(views).handovers(model).findings());
        }
        if (moduleDiagramPort != null && configuration.mavenModules().diagram()) {
            moduleDiagramPort.render(model, environment).ifPresent(diagrams::add);
        }
        final DisplaySettings display = configuration.toDisplaySettings();
        final List<DiagramSpec> rendered = diagrams.stream().map(Diagram::spec).toList();
        final List<String> violations = display.violations(rendered);
        if (!violations.isEmpty()) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, String.join(" ", violations));
        }
        display.unknownDiagrams(rendered)
            .forEach(id -> findings.add(Finding.of(FindingCategory.UNKNOWN_DIAGRAM, null, id)));
        return new RenderingOutcome(diagrams.stream()
            .map(diagram -> diagram.withDisplay(display.profileFor(diagram.spec())))
            .map(diagram -> renderPort.complete(diagram, environment)).toList(), findings, views);
    }

    /**
     * Computes the views of the use cases without drawing anything, e.g. for an application of a workspace that is
     * not run but whose use cases the views of the run continue into.
     *
     * @param model       the model
     * @param environment configuration and input
     * @return the views; empty without a port for them or if they are switched off
     */
    public List<UseCaseView> useCaseViews(final ArchitectureModel model, final RenderingEnvironment environment) {
        return useCaseViews == null || useCaseDiagramPort == null ? List.of() : useCaseViews.views(model, environment);
    }

    /**
     * Decides for the use cases whether they read, from what they reach, without drawing anything.
     *
     * @param model       the model
     * @param environment configuration and input
     * @return the kinds; none without a port for the views or if they are switched off
     */
    public UseCaseKinds useCaseKinds(final ArchitectureModel model, final RenderingEnvironment environment) {
        return useCaseViews == null || useCaseDiagramPort == null ? UseCaseKinds.none()
            : useCaseViews.viewsWithFindings(model, environment).kinds();
    }

    /**
     * Draws the views of the use cases again, e.g. with their continuations in other applications of a workspace;
     * with contract channels in the environment also the diagrams of the adapters, whose channels name them.
     *
     * @param model       the model
     * @param environment configuration, placements, versions and the contract channels of the channels
     * @param views       the views
     * @return the completed diagrams; empty without views and contract channels or without ports for them
     */
    public List<Diagram> renderUseCases(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<UseCaseView> views) {
        final List<Diagram> diagrams = new ArrayList<>();
        if (useCaseDiagramPort != null && !views.isEmpty()) {
            diagrams.addAll(useCaseDiagramPort.render(views, model, environment));
        }
        if (rendersAdaptersAgain(environment)) {
            diagrams.addAll(adapterDiagramPort.render(model, environment));
        }
        final DisplaySettings display = environment.configuration().toDisplaySettings();
        return diagrams.stream()
            .map(diagram -> diagram.withDisplay(display.profileFor(diagram.spec())))
            .map(diagram -> renderPort.complete(diagram, environment)).toList();
    }

    /**
     * Tells whether {@link #renderUseCases} also draws the diagrams of the adapters: with contract channels, when
     * the run draws adapters at all.
     *
     * @param environment configuration and contract channels
     * @return {@code true} if it draws them
     */
    public boolean rendersAdaptersAgain(final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        return adapterDiagramPort != null && !environment.contractChannels().isEmpty()
            && configuration.diagrams().adapters() && configuration.adapters() != null;
    }

    /**
     * One hint per open end of a view: where the chain of a use case ends and why.
     */
    private static List<Finding> openEnds(final List<UseCaseView> views) {
        final List<Finding> findings = new ArrayList<>();
        for (final UseCaseView view : views) {
            for (final OpenEnd open : view.openEnds()) {
                findings.add(Finding.of(FindingCategory.USE_CASE_CHAIN_OPEN, view.entry().type(),
                    view.entry().name(), open.at().simpleName(),
                    open.reason().name().toLowerCase(Locale.ROOT).replace('_', ' ')));
            }
        }
        return findings;
    }

    private void renderWovenSequences(final ArchitectureModel model, final RenderingEnvironment environment,
            final List<Diagram> diagrams, final List<Finding> findings) {
        try {
            enhancementPort.enhance(EnhancementPlan.of(model), model, environment);
            diagrams.addAll(wovenSequenceDiagramPort.render(model, environment));
        } catch (final RuntimeException e) {
            // DomainLifeCycles reads the classes itself and may reject what the own model accepts, e.g. a type that
            // declares itself identity and value object at once; the own model still gives the sequences.
            findings.add(Finding.of(FindingCategory.DLC_REJECTED, null, FailureChain.describe(e)));
            diagrams.addAll(modelSequenceDiagramPort.render(model, environment));
        }
    }
}
