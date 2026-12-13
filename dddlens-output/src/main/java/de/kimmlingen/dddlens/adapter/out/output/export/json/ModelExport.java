package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;
import java.util.Map;

/**
 * Structure of the model export. The records define names and order of the fields of the format; they are
 * independent of the records of the role model, so that renaming there does not change the format.
 *
 * @param formatVersion version of the format
 * @param generator     version of dddlens that wrote the export; left out if unknown
 * @param language      language of the finding messages
 * @param application   analysed application
 * @param basis         where the classes came from; left out for the earlier ways
 * @param types         types in scope, sorted by name
 * @param relations     relations between types
 * @param findings      findings of the run
 * @param adapters        adapters at the edges of the application; left out if the model has none
 * @param partitionKind   what the parts of the application are; left out without declared parts
 * @param partitions      the declared parts with their relationships; left out without declared parts
 * @param foreignConcepts declared concepts of other systems with their users; left out without declaration
 * @param useCases        views of the use cases; left out when they are switched off
 * @param modules         the Maven modules; left out with fewer than two analysed modules
 * @param diagrams        the diagrams with their images; left out without images
 * @param handoverPaths   paths of handovers over tables to the channels; left out without any
 * @param processes       the BPMN processes with their versions, elements and performers; left out without any
 */
@JsonPropertyOrder({"formatVersion", "generator", "language", "application", "basis", "types", "relations",
    "findings", "adapters", "partitionKind", "partitions", "foreignConcepts", "useCases", "handoverPaths",
    "modules", "diagrams", "processes"})
record ModelExport(int formatVersion, @JsonInclude(JsonInclude.Include.NON_NULL) GeneratorExport generator,
        String language, ApplicationExport application, @JsonInclude(JsonInclude.Include.NON_NULL) BasisExport basis,
        List<TypeExport> types,
        List<RelationExport> relations, List<FindingExport> findings,
        @JsonInclude(JsonInclude.Include.NON_NULL) AdaptersExport adapters,
        @JsonInclude(JsonInclude.Include.NON_NULL) String partitionKind,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<PartitionExport> partitions,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<ForeignConceptExport> foreignConcepts,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<UseCasesExport.UseCaseExport> useCases,
        @JsonInclude(JsonInclude.Include.NON_NULL) ModulesExport modules,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<DiagramExport> diagrams,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<UseCasesExport.HandoverPathExport> handoverPaths,
        @JsonInclude(JsonInclude.Include.NON_NULL) ProcessesExport processes) {

    /** Version of the format written by this adapter. */
    static final int FORMAT_VERSION = 1;

    /**
     * A diagram with the images written of it.
     *
     * @param kind     kind of diagram
     * @param id       identifier, the base file name
     * @param title    title
     * @param subject  the type it centres on or the part it shows; left out for overviews
     * @param nomnoml  image from nomnoml relative to the output directory; left out without
     * @param plantUml image from PlantUML relative to the output directory; left out without
     * @param types    all types it centres on when there are several, e.g. the adapters of a group; left out otherwise
     * @param implemented interfaces and ports the shown adapters implement, as {@code implements}; left out for other
     *                 diagrams
     */
    @JsonPropertyOrder({"kind", "id", "title", "subject", "types", "implements", "nomnoml", "plantUml"})
    record DiagramExport(String kind, String id, String title,
            @JsonInclude(JsonInclude.Include.NON_NULL) String subject,
            @JsonInclude(JsonInclude.Include.NON_NULL) String nomnoml,
            @JsonInclude(JsonInclude.Include.NON_NULL) String plantUml,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> types,
            @JsonProperty("implements") @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> implemented) {
    }

    /**
     * Analysed application.
     *
     * @param basePackage     base package of the configuration
     * @param version         version of the application; left out if unknown
     * @param scope           package patterns in scope
     * @param ignoredPackages package patterns left out
     * @param revision        commit of the project; left out unless it is a Git repository of its own or fetched
     * @param code            key figures of its code, collected while reading its sources; left out without
     */
    @JsonPropertyOrder({"basePackage", "version", "scope", "ignoredPackages", "revision", "code"})
    record ApplicationExport(String basePackage, @JsonInclude(JsonInclude.Include.NON_NULL) String version,
            List<String> scope, List<String> ignoredPackages,
            @JsonInclude(JsonInclude.Include.NON_NULL) RevisionExport revision,
            @JsonInclude(JsonInclude.Include.NON_NULL) CodeExport code) {
    }

    /**
     * Key figures of the code.
     *
     * @param files   source files
     * @param lines   lines with content
     * @param largest the largest source files, largest first
     */
    @JsonPropertyOrder({"files", "lines", "largest"})
    record CodeExport(int files, long lines, List<SourceFileExport> largest) {

        /**
         * Converts the figures of the model.
         *
         * @param code figures; {@code null} if unknown
         * @return the export; {@code null} if unknown
         */
        static CodeExport of(final de.kimmlingen.dddlens.domain.model.CodeFacts code) {
            return code == null ? null : new CodeExport(code.files(), code.lines(), code.largest().stream()
                .map(file -> new SourceFileExport(file.type(), file.lines())).toList());
        }
    }

    /**
     * A source file with its lines.
     *
     * @param type  the type it declares
     * @param lines lines with content
     */
    @JsonPropertyOrder({"type", "lines"})
    record SourceFileExport(String type, long lines) {
    }

    /**
     * State of the documented project.
     *
     * @param commit     full commit
     * @param dirty      the project had uncommitted changes
     * @param repository web address of the repository of the project, without credentials; {@code null} if unknown
     */
    @JsonPropertyOrder({"commit", "dirty", "repository"})
    record RevisionExport(String commit, boolean dirty,
            @JsonInclude(JsonInclude.Include.NON_NULL) String repository) {
    }

    /**
     * Type with its effective roles.
     *
     * @param name      qualified name
     * @param kind      kind of type
     * @param roles     effective roles, DDD before hexagonal; empty for a type without role
     * @param placement layer and module; left out if neither is known
     * @param partition part of the application and why; left out without declared parts
     * @param fields    fields by name with the qualified name of their type, in the order of declaration; left out
     *                  without fields
     */
    @JsonPropertyOrder({"name", "kind", "roles", "placement", "partition", "fields"})
    record TypeExport(String name, String kind, List<RoleExport> roles,
            @JsonInclude(JsonInclude.Include.NON_NULL) PlacementExport placement,
            @JsonInclude(JsonInclude.Include.NON_NULL) PartitionRefExport partition,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> fields) {
    }

    /**
     * Part of a type.
     *
     * @param name  name of the part
     * @param basis CLASS, AGGREGATE or PACKAGE
     */
    @JsonPropertyOrder({"name", "basis"})
    record PartitionRefExport(String name, String basis) {
    }

    /**
     * Declared part of the application.
     *
     * @param name           name
     * @param kind           REGULAR or COMMON
     * @param abbreviation   abbreviation
     * @param description    description; left out if none
     * @param classification classification; left out if none
     * @param types          number of types of the part
     * @param relations      relationships to the parts it uses
     */
    @JsonPropertyOrder({"name", "kind", "abbreviation", "description", "classification", "types", "relations"})
    record PartitionExport(String name, String kind, String abbreviation,
            @JsonInclude(JsonInclude.Include.NON_NULL) String description,
            @JsonInclude(JsonInclude.Include.NON_NULL) String classification, int types,
            List<PartitionRelationExport> relations) {
    }

    /**
     * Relationship to a used part.
     *
     * @param upstream     the used part
     * @param kind         kind; {@code null} if none
     * @param declared     whether the kind is declared
     * @param declaredOnly whether the relationship is declared but not backed by the code
     * @param evidence     number of uses
     */
    @JsonPropertyOrder({"upstream", "kind", "declared", "declaredOnly", "evidence"})
    record PartitionRelationExport(String upstream, String kind, boolean declared, boolean declaredOnly,
            int evidence) {
    }

    /**
     * Concepts of another system.
     *
     * @param owner  the system
     * @param types  the declared types
     * @param usedBy uses per part; the part is {@code null} for an application without declared parts
     */
    @JsonPropertyOrder({"owner", "types", "usedBy"})
    record ForeignConceptExport(String owner, List<String> types, List<ConceptUseExport> usedBy) {
    }

    /**
     * Use of concepts by one part.
     *
     * @param partition the part; {@code null} for the whole application
     * @param concepts  used concepts
     * @param types     using types
     */
    @JsonPropertyOrder({"partition", "concepts", "types"})
    record ConceptUseExport(String partition, List<String> concepts, List<String> types) {
    }

    /**
     * Effective role of a type.
     *
     * @param family    role family
     * @param role      role
     * @param source    where the role comes from
     * @param details   set details of the role, sorted by key
     * @param overruled overruled assignments of the same family, in order of precedence
     */
    @JsonPropertyOrder({"family", "role", "source", "details", "overruled"})
    record RoleExport(String family, String role, SourceExport source, Map<String, Object> details,
            List<OverruledExport> overruled) {
    }

    /**
     * Source of a role assignment.
     *
     * @param kind     kind of source
     * @param ref      reference within the source, e.g. marker interface, annotation or rule
     * @param priority priority of the source
     */
    @JsonPropertyOrder({"kind", "ref", "priority"})
    record SourceExport(String kind, String ref, int priority) {
    }

    /**
     * Overruled role assignment.
     *
     * @param role   role that did not take effect
     * @param source where it comes from
     */
    @JsonPropertyOrder({"role", "source"})
    record OverruledExport(String role, SourceExport source) {
    }

    /**
     * Relation between two types.
     *
     * @param from        source type
     * @param to          target type
     * @param kind        kind of relation
     * @param label       label, e.g. a field name; {@code null} without label
     * @param cardinality cardinality
     */
    @JsonPropertyOrder({"from", "to", "kind", "label", "cardinality"})
    record RelationExport(String from, String to, String kind, String label, String cardinality) {
    }

    /**
     * Finding of the run.
     *
     * @param category category
     * @param code     error code
     * @param severity severity, already raised in strict mode
     * @param type     affected type; may be {@code null}
     * @param message  message in the language of the export, without the code
     */
    @JsonPropertyOrder({"category", "code", "severity", "type", "message"})
    record FindingExport(String category, String code, String severity, String type, String message) {
    }

    /**
     * Program that wrote the export.
     *
     * @param dddlens    version of dddlens
     * @param extensions extensions of the run, enabled or not; left out if none are known
     */
    @JsonPropertyOrder({"dddlens", "extensions"})
    record GeneratorExport(String dddlens,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<ExtensionExport> extensions) {
    }

    /**
     * One extension of the run.
     *
     * @param id      identifier
     * @param kind    kind, e.g. {@code technology}
     * @param version version
     * @param origin  where it comes from, e.g. {@code built-in}
     * @param source  Maven coordinate or jar; left out for the shipped ones
     * @param enabled {@code false} if switched off
     */
    @JsonPropertyOrder({"id", "kind", "version", "origin", "source", "enabled"})
    record ExtensionExport(String id, String kind, String version, String origin,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) String source, boolean enabled) {
    }

    /**
     * Layer and module of a type.
     *
     * @param layer  layer; left out if unknown
     * @param module name of the module; left out if unknown
     */
    @JsonPropertyOrder({"layer", "module"})
    record PlacementExport(@JsonInclude(JsonInclude.Include.NON_NULL) LayerExport layer,
            @JsonInclude(JsonInclude.Include.NON_NULL) String module) {
    }

    /**
     * Layer of a type.
     *
     * @param name         name of the layer
     * @param abbreviation abbreviation in the diagrams
     */
    @JsonPropertyOrder({"name", "abbreviation"})
    record LayerExport(String name, String abbreviation) {
    }
}
