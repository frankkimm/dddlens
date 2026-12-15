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
    /** Subsection of a single adapter with its diagram: {@code Adapter {0}}. */
    SUB_ADAPTER,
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
    /** Row: the system the application belongs to. */
    METRIC_SYSTEM,
    /** Text of the link to the overview of the system. */
    SYSTEM_OVERVIEW_LINK,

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
    /** Caption of the diagram of a single adapter: {@code Adapter {0}}. */
    CAPTION_ADAPTER,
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
    SEVERITY_INFO,
    /** Heading of {@link SectionId#PROCESSES}. */
    SECTION_PROCESSES,
    /** Heading of a process: {@code {0} ({1})} with name and key. */
    SUB_PROCESS,
    /** Introduction of the processes. */
    PROCESSES_INTRO,
    /** The leading version of a process, deployed: {@code {0}} the file. */
    PROCESS_LEADING_DEPLOYED,
    /** The leading version of a process, not deployed: {@code {0}} the file. */
    PROCESS_LEADING,
    /** A further version of a process, deployed: {@code {0}} the file. */
    PROCESS_VERSION_DEPLOYED,
    /** A further version of a process, not deployed: {@code {0}} the file. */
    PROCESS_VERSION,
    /** Who deploys a process: {@code {0}} the applications. */
    PROCESS_DEPLOYED_BY,
    /** Introduces the environments and deliveries the application of a process is delivered with. */
    PROCESS_DELIVERED,
    /** Column: definition of a delivery. */
    COL_DELIVERY,
    /** Column: release name of a delivery. */
    COL_RELEASE,
    /** Introduces the other participants of the system the steps of a process call. */
    PROCESS_STEP_CALLS,
    /** Column: what a step calls, e.g. {@code inventory (StockApi)}. */
    COL_CALLS,
    /** Column: the interface or channel a step reaches another participant over. */
    COL_INTERFACE_OR_CHANNEL,
    /** An element only some versions have: {@code {0}}. */
    PROCESS_DIFFERENCE,
    /** Caption of the drawing of a process: {@code {0}} its label. */
    CAPTION_PROCESS,
    /** Column: element of a process. */
    COL_ELEMENT,
    /** Column: work type. */
    COL_WORK_TYPE,
    /** Column: performer of a step. */
    COL_PERFORMER,
    /** Column: details. */
    COL_DETAILS,
    /** Column: the code sending a message. */
    COL_SENDERS,
    /** Column: error code. */
    COL_ERROR,
    /** Column: the code throwing an error. */
    COL_THROWERS,
    /** Column: variable. */
    COL_VARIABLE,
    /** Column: who reads a variable. */
    COL_READERS,
    /** Column: who writes a variable. */
    COL_WRITERS,
    /** Heading of {@link SectionId#PROCESS_MAP}. */
    SECTION_PROCESS_MAP,
    /** Caption of the process map of the system. */
    CAPTION_PROCESS_MAP,
    /** Column: process. */
    COL_PROCESS,
    /** Column: applications performing the steps of a process. */
    COL_PERFORMED_BY,
    /** Column: applications the performers call. */
    COL_REACHES,
    /** Column: processes a process starts. */
    COL_STARTS,
    /** Column: messages to other processes. */
    COL_MESSAGES,
    /** Heading of {@link SectionId#DEPLOYMENT}. */
    SECTION_DEPLOYMENT,
    /** Heading of {@link SectionId#ENVIRONMENT_PROPERTIES}. */
    SECTION_ENVIRONMENT_PROPERTIES,
    /** Heading of {@link SectionId#SYSTEM_DEPLOYMENT}. */
    SECTION_SYSTEM_DEPLOYMENT,
    /** Heading of {@link SectionId#CATALOG}. */
    SECTION_CATALOG,
    /** Column: environment. */
    COL_ENVIRONMENT,
    /** Column: chart with version. */
    COL_CHART,
    /** Column: images. */
    COL_IMAGES,
    /** Column: namespace. */
    COL_NAMESPACE,
    /** Column: resources. */
    COL_RESOURCES,
    /** Delivery whose chart was not rendered. */
    DEPLOYMENT_NOT_RENDERED,
    /** Caption of the tree of resources of an application in an environment; argument: application, environment. */
    CAPTION_RESOURCE_TREE,
    /** Column: entry of the catalogue. */
    COL_ENTRY,
    /** Column: who is responsible. */
    COL_OWNER,
    /** Column: file. */
    COL_FILE,
    /** Column: links, e.g. of an entry of the catalogue. */
    COL_LINKS,
    /** Column: workload. */
    COL_WORKLOAD,
    /** Column: replicas. */
    COL_REPLICAS,
    /** Column: limits. */
    COL_LIMITS,
    /** Column: configuration property. */
    COL_PROPERTY,
    /** Property set by the configuration file of the application; arguments: profile, file with line. */
    PROPERTY_FROM_FILE,
    /** Property set by the configuration of the application at no known place; argument: profile. */
    PROPERTY_FROM_PROFILE,
    /** Property set by a variable of the workload; arguments: variable, configuration or secret with key. */
    PROPERTY_FROM_VARIABLE,
    /** Property without value. */
    PROPERTY_WITHOUT_VALUE,
    /** Property set by nothing, the code reads it with its default. */
    PROPERTY_FROM_CODE_DEFAULT,
    /** Column: the line of the configuration file of the application that names a property. */
    COL_CONFIGURATION_FILE,
    /** Column: who reads a property, channels and places in the code. */
    COL_READ_BY,
    /** Value of a secret, never shown. */
    PROPERTY_SECRET_VALUE,
    /** Column: probes. */
    COL_PROBES,
    /** Column: the access from outside, as kind and name. */
    COL_ACCESS,
    /** Column: hosts of an access. */
    COL_HOSTS,
    /** Column: operations reached. */
    COL_OPERATIONS,
    /** Column: whether management endpoints are reached. */
    COL_MANAGEMENT,
    /** An access that reaches no known operation. */
    REACH_NO_OPERATION,
    /** An access that reaches management endpoints. */
    REACH_MANAGEMENT,
    /** Introduction of the rules of network and mesh at the connections of the system. */
    MESH_INTRO,
    /** Introduction of the processes in the environments, with the versions they run in. */
    PROCESS_ENVIRONMENTS_INTRO,
    /** What is delivered in an environment, differing from the environment before. */
    VERSION_DIFFERS,
    /** Group of environments by the prefix of their names: prefix and number. */
    ENVIRONMENT_GROUP,
    /** Group of environments in one cluster: cluster and number. */
    ENVIRONMENT_GROUP_CLUSTER,
    /** Group of environments defined in one folder: folder and number. */
    ENVIRONMENT_GROUP_FOLDER,
    /** The environments without a cluster: number. */
    ENVIRONMENT_GROUP_WITHOUT_CLUSTER,
    /** The environments in no group: number. */
    ENVIRONMENT_GROUP_FURTHER,
    /** Column: a rule of network or mesh. */
    COL_RULE,
    /** Column: the resource that holds a rule. */
    COL_RULE_RESOURCE,
    /** Kind of rule: a permission to call. */
    MESH_PERMISSION,
    /** Kind of rule: a permission to call a host outside. */
    MESH_EXTERNAL,
    /** Kind of rule: retries, time limit or transport security of the connection. */
    MESH_CONNECTION,
    /** Kind of rule: a rule of the network. */
    MESH_NETWORK,
    /** Heading of {@link SectionId#API_CONTRACTS}. */
    SECTION_API_CONTRACTS,
    /** Column: specification of a contract. */
    COL_SPECIFICATION,
    /** Column: applications that provide a contract. */
    COL_PROVIDERS,
    /** Column: participants that use a contract. */
    COL_USERS,
    /** Column: deviations of the code from a contract. */
    COL_DEVIATIONS,
    /** A user the workspace names for a contract: name of the participant. */
    USER_DECLARED,
    /** A user the workspace names for a contract without a client in the code: name of the participant. */
    USER_DECLARED_WITHOUT_CLIENT,
    /** Deviation: operations without endpoint: application and number. */
    DEVIATION_OPERATIONS_WITHOUT_ENDPOINT,
    /** Deviation: endpoints without specification: application and number. */
    DEVIATION_ENDPOINTS_WITHOUT_CONTRACT,
    /** Deviation: the contract is not used. */
    DEVIATION_UNUSED,
    /** Deviation: a declared user without client: application. */
    DEVIATION_CONSUMED_WITHOUT_CLIENT,
    /** Column: product system; also the heading of the legend of the systems. */
    COL_PRODUCT_SYSTEM,
    /** Column: colour of a product system in the diagrams. */
    COL_COLOR,
    /** Boxes without a product system in the legend. */
    SYSTEM_NONE,
    /** Note of the legend of the systems: each box is a bounded context of its own. */
    SYSTEM_LEGEND_NOTE,
    /** Origin of the system of a box: a component of the catalogue. */
    ORIGIN_CATALOG
}
