package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.finding.Severity;
import de.kimmlingen.dddlens.domain.frontend.AnalysedFrontend;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Result of the system overview: participants, connections of the component diagram, relationships of the context
 * map and findings, each sorted.
 *
 * @param participants       applications and external systems, sorted by name
 * @param interfaceRelations connections between clients, interfaces and external systems
 * @param contextRelations   relationships between bounded contexts and external systems
 * @param findings            findings
 * @param conceptualRelations conceptual dependencies between systems, sorted
 * @param channelRelations    connections of applications over named message channels, sorted
 * @param frontends           the frontends read in the run, with their match
 * @param contracts           the contracts of the applications and the assignments of their channels
 * @param processLinks        the process map: the processes of the applications with what they reach, sorted
 * @param deployment          how the applications are delivered; empty if the workspace names no deliveries
 * @param catalog             the entries of the software catalogue read for the workspace
 * @param apiContracts        the specifications of HTTP operations as contracts, sorted by name
 * @param groups              the systems the applications, frontends and external systems belong to
 */
public record SystemModel(List<SystemParticipant> participants, List<InterfaceRelation> interfaceRelations,
        List<ContextRelation> contextRelations, List<SystemFinding> findings,
        List<ConceptualRelation> conceptualRelations, List<ChannelRelation> channelRelations,
        List<AnalysedFrontend> frontends, SystemContracts contracts, List<ProcessLink> processLinks,
        DeploymentModel deployment, Catalog catalog, List<ApiContract> apiContracts, SystemGroups groups) {

    /**
     * Copies and sorts the lists.
     *
     * @param participants       participants; {@code null} becomes empty
     * @param interfaceRelations connections; {@code null} becomes empty
     * @param contextRelations   relationships; {@code null} becomes empty
     * @param findings           findings; {@code null} becomes empty
     * @param conceptualRelations conceptual dependencies; {@code null} becomes empty
     * @param channelRelations    connections over channels; {@code null} becomes empty
     * @param frontends           the frontends read in the run, with their match; {@code null} becomes empty
     * @param contracts           contracts; {@code null} becomes none
     * @param processLinks        process map; {@code null} becomes empty
     * @param deployment          deliveries; {@code null} becomes none
     * @param catalog             catalogue; {@code null} becomes none
     * @param apiContracts        contracts of HTTP operations; {@code null} becomes empty
     * @param groups              systems of the boxes; {@code null} becomes none
     */
    public SystemModel {
        groups = groups == null ? SystemGroups.NONE : groups;
        apiContracts = apiContracts == null ? List.of() : apiContracts.stream().sorted().toList();
        deployment = deployment == null ? DeploymentModel.NONE : deployment;
        catalog = catalog == null ? Catalog.NONE : catalog;
        participants = participants == null ? List.of()
            : participants.stream().sorted(Comparator.comparing(SystemParticipant::name)).toList();
        interfaceRelations = interfaceRelations == null ? List.of() : interfaceRelations.stream().sorted().toList();
        contextRelations = contextRelations == null ? List.of() : contextRelations.stream().sorted().toList();
        findings = findings == null ? List.of() : findings.stream().sorted().toList();
        conceptualRelations = conceptualRelations == null ? List.of()
            : conceptualRelations.stream().sorted().toList();
        channelRelations = channelRelations == null ? List.of() : channelRelations.stream().sorted().toList();
        frontends = frontends == null ? List.of() : List.copyOf(frontends);
        contracts = contracts == null ? SystemContracts.NONE : contracts;
        processLinks = processLinks == null ? List.of() : processLinks.stream().sorted().toList();
    }

    /**
     * Creates a system without contracts of HTTP operations.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     * @param channelRelations    connections over channels
     * @param frontends           the frontends read in the run
     * @param contracts           contracts
     * @param processLinks        process map
     * @param deployment          deliveries
     * @param catalog             catalogue
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations, final List<ChannelRelation> channelRelations,
            final List<AnalysedFrontend> frontends, final SystemContracts contracts,
            final List<ProcessLink> processLinks, final DeploymentModel deployment, final Catalog catalog) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, channelRelations,
            frontends, contracts, processLinks, deployment, catalog, null, null);
    }

    /**
     * Creates a system whose boxes belong to no system.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     * @param channelRelations    connections over channels
     * @param frontends           the frontends read in the run
     * @param contracts           contracts
     * @param processLinks        process map
     * @param deployment          deliveries
     * @param catalog             catalogue
     * @param apiContracts        contracts of HTTP operations
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations, final List<ChannelRelation> channelRelations,
            final List<AnalysedFrontend> frontends, final SystemContracts contracts,
            final List<ProcessLink> processLinks, final DeploymentModel deployment, final Catalog catalog,
            final List<ApiContract> apiContracts) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, channelRelations,
            frontends, contracts, processLinks, deployment, catalog, apiContracts, null);
    }

    /**
     * Returns this system with the systems its boxes belong to and the findings about them.
     *
     * @param assigned   the systems
     * @param additional findings about the systems
     * @return the system
     */
    public SystemModel withGroups(final SystemGroups assigned, final List<SystemFinding> additional) {
        final List<SystemFinding> all = new java.util.ArrayList<>(findings);
        all.addAll(additional);
        return new SystemModel(participants, interfaceRelations, contextRelations, all, conceptualRelations,
            channelRelations, frontends, contracts, processLinks, deployment, catalog, apiContracts, assigned);
    }

    /**
     * Returns this system with its contracts of HTTP operations and the findings about them.
     *
     * @param contracts  the contracts
     * @param additional findings about the contracts
     * @return the system
     */
    public SystemModel withApiContracts(final List<ApiContract> contracts, final List<SystemFinding> additional) {
        final List<SystemFinding> all = new java.util.ArrayList<>(findings);
        all.addAll(additional);
        return new SystemModel(participants, interfaceRelations, contextRelations, all, conceptualRelations,
            channelRelations, frontends, this.contracts, processLinks, deployment, catalog, contracts, groups);
    }

    /**
     * Creates a system without process map, deliveries and catalogue.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     * @param channelRelations    connections over channels
     * @param frontends           the frontends read in the run
     * @param contracts           contracts
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations, final List<ChannelRelation> channelRelations,
            final List<AnalysedFrontend> frontends, final SystemContracts contracts) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, channelRelations,
            frontends, contracts, null, null, null);
    }

    /**
     * Returns this system with its process map.
     *
     * @param links the processes of the applications with what they reach; with deliveries they name those of
     *              their application
     * @return the system
     */
    public SystemModel withProcessLinks(final List<ProcessLink> links) {
        final List<ProcessLink> delivered = links == null || deployment == null || deployment.isEmpty() ? links
            : links.stream().map(link -> link.withDeliveries(link.deployed()
                ? ProcessLinks.deliveries(deployment, link.application()) : List.of())).toList();
        return new SystemModel(participants, interfaceRelations, contextRelations, findings, conceptualRelations,
            channelRelations, frontends, contracts, delivered, deployment, catalog, apiContracts, groups);
    }
    /**
     * Returns this system with its deliveries, its catalogue and the findings about them.
     *
     * @param delivered  the deliveries
     * @param entries    the catalogue
     * @param additional findings about deliveries and catalogue
     * @return the system
     */
    public SystemModel withDeployment(final DeploymentModel delivered, final Catalog entries,
            final List<SystemFinding> additional) {
        final List<SystemFinding> all = new java.util.ArrayList<>(findings);
        all.addAll(additional);
        // the processes name the environments and deliveries of their application
        final List<ProcessLink> links = processLinks == null || delivered == null ? processLinks
            : processLinks.stream().map(link -> link.withDeliveries(link.deployed()
                ? ProcessLinks.deliveries(delivered, link.application()) : List.of())).toList();
        return new SystemModel(participants, interfaceRelations, contextRelations, all, conceptualRelations,
            channelRelations, frontends, contracts, links, delivered, entries, apiContracts, groups);
    }

    /**
     * Creates a system without contracts.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     * @param channelRelations    connections over channels
     * @param frontends           the frontends read in the run
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations, final List<ChannelRelation> channelRelations,
            final List<AnalysedFrontend> frontends) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, channelRelations,
            frontends, null);
    }

    /**
     * Creates a system without frontends.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     * @param channelRelations    connections over channels
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations, final List<ChannelRelation> channelRelations) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, channelRelations,
            null);
    }

    /**
     * Creates a system without connections over channels.
     *
     * @param participants        participants
     * @param interfaceRelations  connections
     * @param contextRelations    relationships
     * @param findings            findings
     * @param conceptualRelations conceptual dependencies
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings,
            final List<ConceptualRelation> conceptualRelations) {
        this(participants, interfaceRelations, contextRelations, findings, conceptualRelations, null);
    }

    /**
     * Creates a system without conceptual dependencies.
     *
     * @param participants       participants
     * @param interfaceRelations connections
     * @param contextRelations   relationships
     * @param findings           findings
     */
    public SystemModel(final List<SystemParticipant> participants, final List<InterfaceRelation> interfaceRelations,
            final List<ContextRelation> contextRelations, final List<SystemFinding> findings) {
        this(participants, interfaceRelations, contextRelations, findings, null);
    }

    /**
     * Number of findings with a severity.
     *
     * @param severity the severity
     * @return the number
     */
    public long count(final Severity severity) {
        Objects.requireNonNull(severity, "severity");
        return findings.stream().filter(finding -> finding.severity() == severity).count();
    }

    /**
     * Findings that name clients or interfaces that do not exist.
     *
     * @return the findings
     */
    public List<SystemFinding> unknownReferences() {
        return findings.stream().filter(finding -> finding.category() == SystemFinding.Category.UNKNOWN_REFERENCE)
            .toList();
    }

    /**
     * Returns this system with further findings, e.g. those raised while rendering its images.
     *
     * @param additional further findings
     * @return the system with all findings
     */
    public SystemModel withFindings(final List<SystemFinding> additional) {
        final List<SystemFinding> all = new java.util.ArrayList<>(findings);
        all.addAll(additional);
        return new SystemModel(participants, interfaceRelations, contextRelations, all, conceptualRelations,
            channelRelations, frontends, contracts, processLinks, deployment, catalog, apiContracts, groups);
    }
}
