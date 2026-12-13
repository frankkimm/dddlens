package de.kimmlingen.dddlens.adapter.out.yaml;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import de.kimmlingen.dddlens.domain.diagram.DisplayValues;
import de.kimmlingen.dddlens.domain.diagram.LegendLayout;
import de.kimmlingen.dddlens.domain.diagram.OriginDisplay;
import de.kimmlingen.dddlens.domain.diagram.VersionDisplay;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;

/**
 * Structure of {@code dddlens.yaml} as read by Jackson. Unknown keys are rejected; mandatory keys are marked
 * {@code required}.
 *
 * @param version     format version
 * @param basePackage base package
 * @param scope       scope
 * @param sources     role sources
 * @param heuristics  heuristics
 * @param rules       pattern rules
 * @param classes     single assignments
 * @param adapters    adapter diagrams
 * @param diagrams    diagram selection
 * @param output      output options
 * @param display     display options
 * @param layers      layers of package patterns
 * @param modules     abbreviations of modules
 * @param partitionKind    what the parts of the application are
 * @param partitions       parts of the application
 * @param contextRelations declared kinds of relationships between parts
 * @param foreignConcepts  concepts of other systems
 * @param mavenModules     settings of the Maven modules
 * @param conventions      conventions switched on or off by their identifier
 * @param profile          architecture profile whose rules hold without entries; optional
 * @param tables           settings of single tables by table name, e.g. whether one is a handover
 * @param processes        business processes: whether models are read, patterns of performers and deployments
 */
record ConfigurationDocument(
        @JsonProperty(required = true) Integer version,
        @JsonProperty(required = true) String basePackage,
        @JsonProperty(required = true) ScopeDocument scope,
        SourcesDocument sources,
        HeuristicsDocument heuristics,
        List<RuleDocument> rules,
        List<ClassDocument> classes,
        AdaptersDocument adapters,
        DiagramsDocument diagrams,
        OutputDocument output,
        DisplayDocument display,
        List<LayerDocument> layers,
        Map<String, String> modules,
        String partitionKind,
        List<PartitionDocument> partitions,
        List<ContextRelationDocument> contextRelations,
        List<ForeignConceptDocument> foreignConcepts,
        MavenModulesDocument mavenModules,
        Map<String, Boolean> conventions,
        String profile,
        Map<String, TableDocument> tables,
        ProcessesDocument processes) {

    /**
     * Section {@code processes}.
     *
     * @param enabled     whether process models are read; optional, default true
     * @param workers     patterns of performers
     * @param deployments patterns of deployed models
     * @param messages    messages mapped onto channels
     */
    record ProcessesDocument(Boolean enabled, List<WorkerDocument> workers, List<DeploymentDocument> deployments,
            List<MessageDocument> messages) {
    }

    /**
     * A pattern of performers.
     *
     * @param implementing type whose implementations perform
     * @param key          method whose value is the key
     * @param workType     configuration key of the work type
     * @param method       performing method
     * @param registeredBy registering class
     * @param kind         step, companion or jump
     */
    record WorkerDocument(String implementing, String key, String workType, String method, String registeredBy,
            String kind) {
    }

    /**
     * A pattern of deployed models.
     *
     * @param configuration configuration key with *
     * @param kind          resource or processId
     */
    record DeploymentDocument(String configuration, String kind) {
    }

    /**
     * A message mapped onto a channel.
     *
     * @param message  name of the message
     * @param channel  channel
     * @param contract channel of a contract
     */
    record MessageDocument(String message, String channel, String contract) {
    }

    /**
     * Settings of a table.
     *
     * @param handover whether the table is a handover between use cases; optional
     */
    record TableDocument(Boolean handover) {
    }

    /**
     * Settings of the Maven modules.
     *
     * @param diagram       draw the module diagram
     * @param check         check the direction of the dependencies
     * @param severity      severity of the findings on the direction
     * @param layers        layer per module
     * @param libraryGroups further prefixes of libraries and their group
     * @param domainAllowed libraries the domain module may use
     */
    record MavenModulesDocument(Boolean diagram, Boolean check, String severity, Map<String, String> layers,
            Map<String, String> libraryGroups, List<String> domainAllowed) {
    }

    /**
     * Part of the application.
     *
     * @param name           name
     * @param description    description
     * @param kind           {@code shared-kernel} for the common part
     * @param abbreviation   abbreviation
     * @param classification core, supporting or generic
     * @param packages       package patterns
     * @param aggregates     aggregate roots
     * @param classes        classes
     * @param modules        Maven modules
     * @param packageName    package of the part where it differs from its name
     */
    record PartitionDocument(@JsonProperty(required = true) String name, String description, String kind,
            @JsonProperty("package") String packageName,
            String abbreviation, String classification, List<String> packages, List<String> aggregates,
            List<String> classes, List<String> modules) {
    }

    /**
     * Declared kind of a relationship between parts.
     *
     * @param from downstream part
     * @param to   upstream part
     * @param kind kind
     */
    record ContextRelationDocument(@JsonProperty(required = true) String from,
            @JsonProperty(required = true) String to, @JsonProperty(required = true) String kind) {
    }

    /**
     * Concepts of another system.
     *
     * @param owner       the system
     * @param types       types of the application
     * @param description description
     */
    record ForeignConceptDocument(@JsonProperty(required = true) String owner, List<String> types,
            String description) {
    }

    /**
     * Display options for all diagrams, with the options per family and per diagram.
     *
     * @param legend       legend on or off
     * @param legendLayout arrangement of the legend
     * @param fields       fields on or off
     * @param methods      methods on or off
     * @param layout       layout of the domain diagrams
     * @param origin       abbreviation of the origin
     * @param versions     versions in the footer
     * @param domain       options of the domain diagrams
     * @param adapters     options of the adapter diagrams
     * @param sequences    options of the sequence diagrams
     * @param diagrams     options per diagram identifier
     */
    record DisplayDocument(Boolean legend,
            @JsonDeserialize(using = DisplayValueDeserializers.LegendLayoutValue.class) LegendLayout legendLayout,
            Boolean fields,
            Boolean methods,
            @JsonDeserialize(using = DisplayValueDeserializers.LayoutValue.class) String layout,
            @JsonDeserialize(using = DisplayValueDeserializers.OriginValue.class) OriginDisplay origin,
            @JsonDeserialize(using = DisplayValueDeserializers.VersionsValue.class) VersionDisplay versions,
            DisplayLevelDocument domain,
            DisplayLevelDocument adapters,
            DisplayLevelDocument sequences,
            Map<String, DisplayLevelDocument> diagrams) {

        /**
         * Returns the options for all diagrams.
         *
         * @return the options
         */
        DisplayValues values() {
            return new DisplayValues(legend, legendLayout, fields, methods, layout, origin, versions);
        }
    }

    /**
     * Display options of one family or one diagram.
     *
     * @param legend       legend on or off
     * @param legendLayout arrangement of the legend
     * @param fields       fields on or off
     * @param methods      methods on or off
     * @param layout       layout
     * @param origin       abbreviation of the origin
     * @param versions     versions in the footer
     */
    record DisplayLevelDocument(Boolean legend,
            @JsonDeserialize(using = DisplayValueDeserializers.LegendLayoutValue.class) LegendLayout legendLayout,
            Boolean fields,
            Boolean methods,
            @JsonDeserialize(using = DisplayValueDeserializers.LayoutValue.class) String layout,
            @JsonDeserialize(using = DisplayValueDeserializers.OriginValue.class) OriginDisplay origin,
            @JsonDeserialize(using = DisplayValueDeserializers.VersionsValue.class) VersionDisplay versions) {

        /**
         * Returns the options of the level.
         *
         * @return the options
         */
        DisplayValues values() {
            return new DisplayValues(legend, legendLayout, fields, methods, layout, origin, versions);
        }
    }

    /**
     * Layer of a package pattern.
     *
     * @param pattern      package pattern relative to the base package
     * @param name         name of the layer
     * @param abbreviation abbreviation
     */
    record LayerDocument(@JsonProperty(value = "package", required = true) String pattern,
            @JsonProperty(required = true) String name,
            @JsonProperty(required = true) String abbreviation) {
    }

    /**
     * Scope section.
     *
     * @param packages       packages in scope
     * @param ignorePackages ignored packages
     * @param ignoreClasses  ignored classes
     */
    record ScopeDocument(@JsonProperty(required = true) List<String> packages, List<String> ignorePackages,
            List<String> ignoreClasses) {
    }

    /**
     * Sources section.
     *
     * @param dlcMarkers DLC markers
     * @param jmolecules jMolecules
     * @param yaml       YAML
     */
    record SourcesDocument(Boolean dlcMarkers, Boolean jmolecules, Boolean yaml) {
    }

    /**
     * Heuristics section.
     *
     * @param inheritRoleToSubtypes role inheritance switch
     */
    record HeuristicsDocument(Boolean inheritRoleToSubtypes) {
    }

    /**
     * Pattern rule.
     *
     * @param id         identifier
     * @param pattern    package pattern
     * @param kind       kind of type
     * @param nameSuffix name suffix
     * @param supertype  supertype
     * @param role       roles
     * @param priority   priority
     * @param query      query flag for domain commands
     */
    record RuleDocument(String id,
            @JsonProperty(value = "package", required = true) String pattern,
            @JsonDeserialize(using = KindDeserializer.class) TypeKind kind,
            String nameSuffix,
            String supertype,
            @JsonProperty(required = true) @JsonDeserialize(using = RolesDeserializer.class) RoleList role,
            Integer priority,
            Boolean query) {
    }

    /**
     * Single assignment.
     *
     * @param className    class name
     * @param role         roles or {@code IGNORE}
     * @param identity     identity field
     * @param identityOf   identity owner
     * @param aggregate    managed aggregate
     * @param valueType    value type of an identity
     * @param readModel    read model of a query handler
     * @param projectionOf projection sources
     * @param readsFrom    read aggregates
     * @param writesTo     written aggregates
     * @param query        query flag
     */
    record ClassDocument(
            @JsonProperty(value = "class", required = true) String className,
            @JsonProperty(required = true) @JsonDeserialize(using = RolesDeserializer.class) RoleList role,
            String identity,
            String identityOf,
            String aggregate,
            String valueType,
            String readModel,
            List<String> projectionOf,
            List<String> readsFrom,
            List<String> writesTo,
            Boolean query) {
    }

    /**
     * Roles of an entry; {@code ignore} is set for {@code role: IGNORE}.
     *
     * @param roles  roles
     * @param ignore ignore flag
     */
    record RoleList(List<Role> roles, boolean ignore) {
    }

    /**
     * Adapters section.
     *
     * @param apiModelPackage API model package
     * @param in              primary adapters
     * @param out             secondary adapters
     */
    record AdaptersDocument(String apiModelPackage, InDocument in, OutDocument out) {
    }

    /**
     * Primary adapters.
     *
     * @param pattern package pattern
     * @param exclude excluded classes
     */
    record InDocument(@JsonProperty("package") String pattern, List<String> exclude) {
    }

    /**
     * Secondary adapters.
     *
     * @param pattern     package pattern
     * @param portPackage port package pattern
     * @param schema      schema sources
     * @param groups      detail diagram groups
     */
    record OutDocument(@JsonProperty("package") String pattern, String portPackage, SchemaDocument schema,
            Map<String, List<String>> groups) {
    }

    /**
     * Schema sources.
     *
     * @param liquibaseChangelogs class-path directory of Liquibase changelogs
     */
    record SchemaDocument(String liquibaseChangelogs) {
    }

    /**
     * Diagrams section.
     *
     * @param overview            overview
     * @param perAggregate        per aggregate
     * @param aggregateFlows      flows per aggregate
     * @param topics              topics
     * @param adapters            adapter diagrams
     * @param sequences           sequence diagrams
     * @param sequenceEntryPoints sequence entry points
     * @param aggregateFlowsFrom  flow sources per aggregate
     * @param excludeAggregates   aggregates without a diagram of their own
     * @param perPartition        domain diagram per part
     * @param perBoundedContext   same as perPartition
     * @param perArea             domain diagram per area of the domain picture, without aggregates
     * @param allUseCases         sequence diagrams for every use case, also for reading ones
     * @param useCases            views of the use cases: {@code true}, {@code false} or the detailed settings
     * @param areaOverviewFrom    from how many areas the domain picture becomes an overview of its areas; 0 never
     */
    record DiagramsDocument(Boolean overview, Boolean perAggregate, Map<String, List<String>> aggregateFlows,
            Map<String, TopicDocument> topics, Boolean adapters, Boolean sequences, List<String> sequenceEntryPoints,
            Map<String, List<String>> aggregateFlowsFrom, List<String> excludeAggregates, Boolean perPartition,
            Boolean perBoundedContext, Boolean perArea, Boolean allUseCases,
            @JsonDeserialize(using = UseCasesDeserializer.class) UseCasesDocument useCases,
            Integer areaOverviewFrom) {
    }

    /**
     * Settings of the views of the use cases; {@code useCases: true} or {@code false} is the short form of
     * {@code enabled}.
     *
     * @param enabled                 views are made
     * @param select                  {@code all} or {@code writing}
     * @param include                 only these entries
     * @param exclude                 these entries never
     * @param maxParticipantsPerLayer above this number of participants in a layer the diagram condenses them
     * @param access                  access of port methods to their tables
     */
    record UseCasesDocument(Boolean enabled, String select, List<String> include, List<String> exclude,
            Integer maxParticipantsPerLayer, List<AccessDocument> access) {
    }

    /**
     * Access of a port method to its tables.
     *
     * @param method the port method as {@code Type.method}
     * @param access {@code read}, {@code write} or {@code none} for all its tables
     * @param tables exceptions by table name
     */
    record AccessDocument(@JsonProperty(required = true) String method, String access, Map<String, String> tables) {
    }

    /**
     * Topic.
     *
     * @param flowsTo   flow targets
     * @param flowsFrom flow sources (optional)
     */
    record TopicDocument(@JsonProperty(required = true) List<String> flowsTo, List<String> flowsFrom) {
    }

    /**
     * Output section.
     *
     * @param directory    directory
     * @param formats      formats
     * @param language     language
     * @param layout       layout
     * @param fileNames    naming scheme
     * @param overviewName overview name
     * @param title        title prefix
     * @param reportName   report file name
     * @param modelExport  write the model export; {@code null} for the default
     * @param svg          rendering of the images
     * @param page         diagram page
     * @param documentation documentation pages next to handwritten documentation
     */
    record OutputDocument(String directory, List<String> formats, String language, String layout, String fileNames,
            String overviewName, String title, String reportName, Boolean modelExport, SvgDocument svg,
            PageDocument page, DocumentationDocument documentation) {
    }

    /**
     * Rendering of the images.
     *
     * @param sources    text forms rendered to images
     * @param layout     layout engine of the PlantUML images
     * @param background background
     * @param versions   versions of the rendering libraries by library name
     * @param timeout    time limit for one diagram, e.g. {@code 60s}
     * @param isolation  separation of the renderers from the build
     * @param cache      {@code false} to render the images of process models every time; {@code null} for the cache
     */
    record SvgDocument(List<String> sources, String layout, String background, Map<String, String> versions,
            String timeout, String isolation, Boolean cache) {
    }

    /**
     * Diagram page.
     *
     * @param enabled {@code true} to write the page; {@code null} for the default
     * @param source  text form whose images the page shows
     * @param name    file name
     */
    record PageDocument(Boolean enabled, String source, String name) {
    }
}
