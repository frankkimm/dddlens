package de.kimmlingen.dddlens.domain.documentation;

/**
 * The fixed texts of the pages; the formats translate them. Arguments are inserted for {@code {0}}, {@code {1}}, ….
 */
public enum TextKey {

    /** Title of an architecture page: {@code {0} – architecture}. */
    PAGE_APPLICATION,
    /** Title of the overview page: {@code {0} – system}. */
    PAGE_SYSTEM,

    /** Heading of {@link SectionId#OVERVIEW}. */
    SECTION_OVERVIEW,
    /** Heading of {@link SectionId#PARTS}. */
    SECTION_PARTS,
    /** Heading of {@link SectionId#MODULES}. */
    SECTION_MODULES,
    /** Heading of {@link SectionId#DOMAIN}. */
    SECTION_DOMAIN,
    /** Heading of {@link SectionId#USE_CASES}. */
    SECTION_USE_CASES,
    /** Heading of {@link SectionId#PORTS_AND_ADAPTERS}. */
    SECTION_PORTS_AND_ADAPTERS,
    /** Heading of {@link SectionId#INTERFACES}. */
    SECTION_INTERFACES,
    /** Heading of {@link SectionId#PERSISTENCE}. */
    SECTION_PERSISTENCE,
    /** Heading of {@link SectionId#FINDINGS}. */
    SECTION_FINDINGS,
    /** Heading of {@link SectionId#CONTEXT}. */
    SECTION_CONTEXT,
    /** Heading of {@link SectionId#SYSTEMS}. */
    SECTION_SYSTEMS,
    /** Heading of {@link SectionId#RELATIONS}. */
    SECTION_RELATIONS,
    /** Heading of {@link SectionId#APPLICATIONS}. */
    SECTION_APPLICATIONS,
    /** Heading of {@link SectionId#UNUSED_INTERFACES}. */
    SECTION_UNUSED_INTERFACES,
    /** Heading of {@link SectionId#SYSTEM_FINDINGS}. */
    SECTION_SYSTEM_FINDINGS,

    /** Subsection of a part: {@code {0}}. */
    SUB_PART,
    /** Subsection of an aggregate: {@code Aggregate {0}}. */
    SUB_AGGREGATE,
    /** Subsection of a use case: {@code {0}}. */
    SUB_USE_CASE,
    /** Subsection of inbound ports. */
    SUB_INBOUND,
    /** Subsection of outbound ports. */
    SUB_OUTBOUND,
    /** Subsection of an offered interface: {@code Offered: {0}}. */
    SUB_OFFERED,
    /** Subsection of the endpoints offered without an interface description. */
    SUB_ENDPOINTS,
    /** Subsection of the used interfaces. */
    SUB_USED,
    /** Subsection of the message channels. */
    SUB_CHANNELS,
    /** Subsection of the paths over tables to the channels. */
    SUB_HANDOVERS,
    /** Introduction to the handover paths. */
    HANDOVERS_INTRO,
    /** Heading of a handover path: {@code Path to {0}}. */
    HANDOVER_PATH,
    /** Start of the step with the use cases that start a path. */
    HANDOVER_TRIGGERS,
    /** A path without a use case that starts it. */
    HANDOVER_WITHOUT_TRIGGER,
    /** The types written on a path: {@code (serialised: {0})}. */
    HANDOVER_SERIALIZED,
    /** Subsection of the interfaces without a known consumer. */
    SUB_WITHOUT_CONSUMER,
    /** Subsection of the services of the domain. */
    SUB_DOMAIN_SERVICES,
    /** Subsection of the events of the domain. */
    SUB_EVENTS,
    /** Subsection of the application models. */
    SUB_APPLICATION_MODELS,
    /** Subsection of the foreign keys. */
    SUB_FOREIGN_KEYS,

    /** Column: metric. */
    COL_METRIC,
    /** Column: value. */
    COL_VALUE,
    /** Column: aggregate. */
    COL_AGGREGATE,
    /** Column: identity. */
    COL_IDENTITY,
    /** Column: entities. */
    COL_ENTITIES,
    /** Column: values. */
    COL_VALUES,
    /** Column: repository. */
    COL_REPOSITORY,
    /** Column: type. */
    COL_TYPE,
    /** Column: kind. */
    COL_KIND,
    /** Column: part. */
    COL_PART,
    /** Column: use case. */
    COL_USE_CASE,
    /** Column: input. */
    COL_INPUT,
    /** Column: implemented by. */
    COL_IMPLEMENTED_BY,
    /** Column: outbound ports. */
    COL_OUTBOUND_PORTS,
    /** Column: endpoints. */
    COL_ENDPOINTS,
    /** Column: port. */
    COL_PORT,
    /** Column: adapter. */
    COL_ADAPTER,
    /** Column: interface. */
    COL_INTERFACE,
    /** Column: role. */
    COL_ROLE,
    /** Column: target. */
    COL_TARGET,
    /** Column: operation. */
    COL_OPERATION,
    /** Column: method. */
    COL_METHOD,
    /** Column: path. */
    COL_PATH,
    /** Column: client. */
    COL_CLIENT,
    /** Column: counterpart. */
    COL_COUNTERPART,
    /** Column: channel. */
    COL_CHANNEL,
    /** Column: technology. */
    COL_TECHNOLOGY,
    /** Column: direction. */
    COL_DIRECTION,
    /** Column: table. */
    COL_TABLE,
    /** Column: persistence type. */
    COL_PERSISTENCE_TYPE,
    /** Column: from. */
    COL_FROM,
    /** Column: to. */
    COL_TO,
    /** Column: severity. */
    COL_SEVERITY,
    /** Column: code. */
    COL_CODE,
    /** Column: message. */
    COL_MESSAGE,
    /** Column: system. */
    COL_SYSTEM,
    /** Column: description. */
    COL_DESCRIPTION,
    /** Column: state. */
    COL_STATE,
    /** Column: origin. */
    COL_ORIGIN,
    /** Column: application. */
    COL_APPLICATION,
    /** Column: version. */
    COL_VERSION,
    /** Column: revision. */
    COL_REVISION,
    /** Column: types. */
    COL_TYPES,
    /** Column: findings. */
    COL_FINDINGS,
    /** Column: classification. */
    COL_CLASSIFICATION,

    /** Metric: aggregates. */
    METRIC_AGGREGATES,
    /** Metric: use cases. */
    METRIC_USE_CASES,
    /** Metric: inbound / outbound ports. */
    METRIC_PORTS,
    /** Metric: inbound / outbound adapters. */
    METRIC_ADAPTERS,
    /** Metric: types in scope / with role. */
    METRIC_TYPES,
    /** Metric: findings (error / warning / info). */
    METRIC_FINDINGS,
    /** Row: source files. */
    METRIC_FILES,
    /** Row: lines of code. */
    METRIC_LINES,
    /** Row: the largest classes with their lines. */
    METRIC_LARGEST,

    /** The origin line of the overview: {@code {0} · dddlens {1}}. */
    GENERATED_FROM,
    /** Kind of a use case: reading. */
    KIND_READING,
    /** Kind of a use case: writing. */
    KIND_WRITING,
    /** No adapter implements the port. */
    NO_ADAPTER_FOUND,
    /** Unknown counterpart. */
    UNKNOWN,
    /** Tables of a database: {@code tables {0}}. */
    TABLES,
    /** A database whose tables are unknown: {@code database {0} (tables unknown)}. */
    DATABASE_TABLES_UNKNOWN,
    /** An external system: {@code {0} ({1})}. */
    EXTERNAL_SYSTEM,
    /** A channel: {@code channel {0}}. */
    CHANNEL,
    /** Direction of a channel: sent. */
    SENT,
    /** Direction of a channel: received. */
    RECEIVED,
    /** The consumers of the interfaces could not be determined. */
    CONSUMERS_NOT_DETERMINABLE,
    /** A declared relation names no interface: consumer undetermined. */
    CONSUMER_UNDETERMINED,
    /** The use case touches several parts: {@code also in {0}}. */
    ALSO_IN_PARTS,
    /** Link text of a sequence diagram. */
    LINK_SEQUENCE,
    /** Link text of a view of a use case. */
    LINK_VIEW,
    /** Link text of the page of an application. */
    LINK_PAGE,
    /** State of an application: documented. */
    STATE_DOCUMENTED,
    /** State of an application: failed, the page is stale: {@code failed: {0} (page stale)}. */
    STATE_FAILED,
    /** State of a system: planned. */
    STATE_PLANNED,
    /** State of a system: in use. */
    STATE_EXISTING,
    /** Origin of a relation: derived from the code. */
    ORIGIN_DERIVED,
    /** Origin of a relation: declared in the workspace file. */
    ORIGIN_DECLARED,
    /** Origin of a relation over a channel: the same name from the values of the configuration. */
    ORIGIN_CONFIGURATION,
    /** Origin of a relation over a channel: both ends assigned to the same contract channel. */
    ORIGIN_CONTRACT,
    /** Origin of a relation over a channel: an assignment or an external system in the workspace file. */
    ORIGIN_WORKSPACE,
    /** Caption of the context map. */
    CAPTION_CONTEXT_MAP,
    /** Caption of the components. */
    CAPTION_COMPONENTS,
    /** Caption of the diagram of a contract channel: {@code Contract channel {0}}. */
    CAPTION_CONTRACT_CHANNEL,
    /** Caption of the domain overview. */
    CAPTION_DOMAIN_OVERVIEW,
    /** Caption of an aggregate: {@code Aggregate {0}}. */
    CAPTION_AGGREGATE,
    /** Caption of the view of a use case: {@code Use case {0}}. */
    CAPTION_USE_CASE,
    /** Caption of an overview of adapters: {@code {0}}. */
    CAPTION_ADAPTERS,
    /** Caption of the context map of the parts. */
    CAPTION_PARTS,
    /** Caption of the module diagram. */
    CAPTION_MODULES,
    /** Column: module. */
    COL_MODULE,
    /** Column: layer. */
    COL_LAYER,
    /** Column: modules depended on. */
    COL_DEPENDS_ON,
    /** Origin of the layer of a module: the roles of its types. */
    LAYER_FROM_ROLES,
    /** Origin of the layer of a module: the configuration. */
    LAYER_CONFIGURED,
    /** Layer of a module not analysed. */
    MODULE_NOT_ANALYSED,
    /** Layer of a module: inbound adapters. */
    MODULE_LAYER_INBOUND_ADAPTER,
    /** Layer of a module: application. */
    MODULE_LAYER_APPLICATION,
    /** Layer of a module: domain. */
    MODULE_LAYER_DOMAIN,
    /** Layer of a module: outbound adapters. */
    MODULE_LAYER_OUTBOUND_ADAPTER,
    /** Layer of a module: configuration. */
    MODULE_LAYER_CONFIGURATION,
    /** Layer of a module: types of several layers. */
    MODULE_LAYER_MIXED,
    /** Layer of a module: without types with a role. */
    MODULE_LAYER_UNDETERMINED,
    /** Severity: error. */
    SEVERITY_ERROR,
    /** Severity: warning. */
    SEVERITY_WARNING,
    /** Severity: info. */
    SEVERITY_INFO
}
