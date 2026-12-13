package de.kimmlingen.dddlens.application.workspace.service;

import de.kimmlingen.dddlens.application.diagrams.port.out.DiagramFiles;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageSources;
import de.kimmlingen.dddlens.application.diagrams.port.out.PageWriteResult;
import de.kimmlingen.dddlens.application.diagrams.service.DiagramNaming;
import de.kimmlingen.dddlens.application.diagrams.service.DocumentationPagesService;
import de.kimmlingen.dddlens.application.rolemodel.model.Provenance;
import de.kimmlingen.dddlens.application.workspace.model.DocumentedApplication;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.documentation.ApplicationPageAssembler;
import de.kimmlingen.dddlens.domain.documentation.DeploymentSections;
import de.kimmlingen.dddlens.domain.documentation.DocumentationSettings;
import de.kimmlingen.dddlens.domain.documentation.Page;
import de.kimmlingen.dddlens.domain.documentation.PageHeader;
import de.kimmlingen.dddlens.domain.documentation.SystemPageAssembler;
import de.kimmlingen.dddlens.domain.documentation.SystemPageInput;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.output.Document;
import de.kimmlingen.dddlens.domain.source.SourceCopies;
import de.kimmlingen.dddlens.domain.system.SystemContracts;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.UnusedInterfaces;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Writes the documentation pages of a workspace with the settings of the workspace file: the page of every documented
 * application with its interfaces without a known consumer and, after a run of all applications, the overview page of
 * the system. A run of selected applications writes only their pages; the page of an application whose run failed
 * stays as it is.
 */
public class WorkspacePagesService {

    private final DocumentationPagesService pages;

    /**
     * Creates the service.
     *
     * @param pages builds, renders and writes the pages
     */
    public WorkspacePagesService(final DocumentationPagesService pages) {
        this.pages = Objects.requireNonNull(pages, "pages");
    }

    /**
     * Writes the pages without copies of fetched repositories.
     *
     * @param workspace      the workspace with its settings
     * @param applications   the applications of the run, in their order
     * @param documented     what the run of each documented application left, by name
     * @param failures       why the run of an application failed, by name
     * @param system         the system model after a run of all applications; empty otherwise
     * @param dddlensVersion version of dddlens; {@code null} if unknown
     * @return findings of writing, by the name of the application they concern; the overview page under its name
     */
    public Map<String, List<Finding>> write(final Workspace workspace, final List<Application> applications,
            final Map<String, DocumentedApplication> documented, final Map<String, String> failures,
            final Optional<SystemModel> system, final String dddlensVersion) {
        return write(workspace, applications, documented, failures, system, dddlensVersion, SourceCopies.NONE);
    }

    /**
     * Writes the pages.
     *
     * @param workspace      the workspace with its settings
     * @param applications   the applications of the run, in their order
     * @param documented     what the run of each documented application left, by name
     * @param failures       why the run of an application failed, by name
     * @param system         the system model after a run of all applications; empty otherwise
     * @param dddlensVersion version of dddlens; {@code null} if unknown
     * @param copies         the copies of the repositories the run fetched, for the links into their files
     * @return findings of writing, by the name of the application they concern; the overview page under its name
     */
    public Map<String, List<Finding>> write(final Workspace workspace, final List<Application> applications,
            final Map<String, DocumentedApplication> documented, final Map<String, String> failures,
            final Optional<SystemModel> system, final String dddlensVersion, final SourceCopies copies) {
        final DocumentationSettings settings = workspace.documentation();
        final PageSources sources = new PageSources(null, null, null, null, copies);
        if (!settings.enabled()) {
            return Map.of();
        }
        final Path target = settings.directory();
        final String extension = "." + settings.format().extension();
        final String language = workspace.system().language();
        final Map<String, String> links = new LinkedHashMap<>();
        workspace.applications().forEach(application -> links.put(ApplicationPageAssembler.pageId(
            application.name()), ApplicationPageAssembler.pageId(application.name()) + extension));
        // the overview page of the system is written only after a run of all applications
        final String systemPage = system.isPresent() ? settings.indexName() : null;
        if (systemPage != null) {
            links.put(systemPage, systemPage + extension);
        }
        // the trees of resources are written with the system; the pages of the system and of the applications link them
        final Map<String, DiagramFiles> trees = new LinkedHashMap<>();
        system.ifPresent(model -> model.deployment().placements().forEach(placement -> systemDiagram(target,
            workspace.system().output(), ResourceTreeDrawing.id(placement.environment(),
                placement.application()), trees)));
        final List<Document> written = new ArrayList<>();
        final Map<String, String> owners = new LinkedHashMap<>();
        final UnusedInterfaces unused = new UnusedInterfaces();
        for (final Application application : applications) {
            final DocumentedApplication entry = documented.get(application.name());
            if (entry == null || entry.generated() == null) {
                continue;
            }
            final Provenance provenance = new Provenance(application.name(), application.version(), dddlensVersion);
            final Page page = DeploymentSections.withDeployment(pages.applicationPage(entry.model(),
                entry.generated(), provenance, system.map(model -> unused.of(model, application.name()))
                    .orElse(null), settings, systemPage), system.orElse(null), application.name(),
                settings.sections());
            final Document document = pages.render(page, settings, language, target, entry.output(),
                entry.generated(), DiagramNaming.of(entry.model().configuration().output()), links, trees,
                withCopies(pages.sources(page, entry.input().provenance()), copies));
            written.add(document);
            owners.put(document.fileName(), application.name());
        }
        if (system.isPresent()) {
            final List<SystemPageInput.ApplicationEntry> entries = new ArrayList<>();
            for (final Application application : workspace.applications()) {
                final boolean hasPage = documented.containsKey(application.name())
                    || failures.containsKey(application.name());
                entries.add(new SystemPageInput.ApplicationEntry(application.name(), application.version(),
                    hasPage ? ApplicationPageAssembler.pageId(application.name()) : null,
                    failures.get(application.name())));
            }
            final Path systemOutput = workspace.system().output();
            final Map<String, DiagramFiles> diagrams = new LinkedHashMap<>();
            final String contextMap = systemDiagram(target, systemOutput, "system-context-map", diagrams);
            final String components = systemDiagram(target, systemOutput, "system-components", diagrams);
            final Map<String, String> contractChannels = new LinkedHashMap<>();
            for (final ApiSpecification specification : system.get().contracts().distinct()) {
                for (final ContractChannel channel : specification.channels()) {
                    final String diagram = systemDiagram(target, systemOutput,
                        SystemContracts.diagramName(specification.name(), channel.name()), diagrams);
                    if (diagram != null) {
                        contractChannels.put(specification.name() + "#" + channel.name(), diagram);
                    }
                }
            }
            diagrams.putAll(trees);
            final Page page = new SystemPageAssembler().assemble(new SystemPageInput(settings.indexName(),
                new PageHeader(workspace.directory().getFileName().toString(), null, null, dddlensVersion),
                system.get(), entries, unused.find(system.get()), contextMap, components, settings.sections(),
                contractChannels, systemDiagram(target, systemOutput, "system-process-map", diagrams)));
            final Document index = pages.render(page, settings, language, diagrams, links, sources);
            written.add(index);
            owners.put(index.fileName(), settings.indexName());
        }
        // A complete run is responsible for every page, except those of applications whose run failed.
        final Set<String> scope = system.isPresent() && failures.isEmpty() ? null
            : new TreeSet<>(written.stream().map(Document::fileName).toList());
        final PageWriteResult result = pages.writePages(target, written, scope);
        final Map<String, List<Finding>> findings = new LinkedHashMap<>();
        for (final String foreign : result.foreign()) {
            findings.computeIfAbsent(owners.getOrDefault(foreign, foreign), key -> new ArrayList<>()).add(
                Finding.of(FindingCategory.FOREIGN_FILE_IN_TARGET, null, target.resolve(foreign).toString()));
        }
        return findings;
    }

    /** The sources of the project of a page, together with the copies of the repositories the run fetched. */
    private static PageSources withCopies(final PageSources own, final SourceCopies copies) {
        return new PageSources(own.repository(), own.commit(), own.copy(), own.types(), copies);
    }

    private static String systemDiagram(final Path target, final Path systemOutput, final String name,
            final Map<String, DiagramFiles> diagrams) {
        if (systemOutput == null) {
            return null;
        }
        final String image = existing(target, systemOutput, name, ".plantuml.svg", ".svg", ".nomnoml.svg");
        final String html = existing(target, systemOutput, name, ".html");
        final String source = existing(target, systemOutput, name, ".puml", ".nomnoml");
        if (image == null && html == null && source == null) {
            return null;
        }
        final String key = "SYSTEM:" + name;
        diagrams.put(key, new DiagramFiles(null, image, html, source));
        return key;
    }

    private static String existing(final Path target, final Path folder, final String name,
            final String... extensions) {
        for (final String extension : extensions) {
            final Path file = folder.resolve(name + extension);
            if (Files.isRegularFile(file)) {
                return DocumentationPagesService.relative(target, file);
            }
        }
        return null;
    }
}
