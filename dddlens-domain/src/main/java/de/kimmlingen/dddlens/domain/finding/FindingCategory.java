package de.kimmlingen.dddlens.domain.finding;

/**
 * Category of a finding with error code, default severity, severity in strict mode and English message pattern
 * ({@link java.text.MessageFormat} syntax).
 */
public enum FindingCategory {
    /** A code marker and the YAML configuration assign different roles. */
    CONFLICT_CODE_YAML("DDDLENS-101", Severity.WARNING, Severity.ERROR,
        "{0}: role {1} from {2} overrules role {3} from {4}."),
    /** Several pattern rules with the same highest priority assign different roles. */
    AMBIGUOUS_RULES("DDDLENS-102", Severity.ERROR, Severity.ERROR,
        "{0}: rules with the same priority assign different roles: {1}."),
    /** A type in scope has no role. */
    UNASSIGNED_IN_SCOPE("DDDLENS-103", Severity.WARNING, Severity.ERROR, "{0} has no role."),
    /** A configuration entry refers to a type that does not exist or a rule matches no type. */
    ORPHAN_CONFIG_ENTRY("DDDLENS-104", Severity.WARNING, Severity.ERROR, "{0} matches no type."),
    /** The identity field of an aggregate root or entity cannot be determined. */
    MISSING_IDENTITY("DDDLENS-105", Severity.ERROR, Severity.ERROR,
        "{0} ({1}): the identity field cannot be determined unambiguously; candidates: {2}. Set identity."),
    /** The identity field has a type without the role IDENTITY. */
    IDENTITY_NOT_IDENTITY("DDDLENS-106", Severity.ERROR, Severity.ERROR,
        "{0}: the identity field {1} has the type {2}, which has no role IDENTITY."),
    /** identityOf refers to a type that is no aggregate root with the same identity. */
    INVALID_IDENTITY_OF("DDDLENS-107", Severity.ERROR, Severity.ERROR,
        "{0}: identityOf {1} must be an AGGREGATE_ROOT with the same identity ({2})."),
    /** A repository has no managed aggregate root. */
    REPOSITORY_WITHOUT_AGGREGATE("DDDLENS-108", Severity.ERROR, Severity.ERROR,
        "{0}: a repository needs an aggregate with the role AGGREGATE_ROOT."),
    /** A marker or annotation is not known to dddlens. */
    UNKNOWN_MARKER("DDDLENS-109", Severity.INFO, Severity.INFO, "{0}: unknown marker {1} ignored."),
    /** No type has any role. */
    NO_ROLES_AT_ALL("DDDLENS-110", Severity.INFO, Severity.INFO, "No type has a role; no diagram is rendered."),
    /**
     * DomainLifeCycles rejected the model while deriving the sequence diagrams with aggregates; the sequence diagrams
     * are drawn from the own model instead.
     */
    DLC_REJECTED("DDDLENS-111", Severity.WARNING, Severity.ERROR,
        "DomainLifeCycles rejected the model for the sequence diagrams; they are drawn from the own model: {0}"),
    /** Display options are set for a diagram identifier that matches no diagram of the run. */
    UNKNOWN_DIAGRAM("DDDLENS-112", Severity.WARNING, Severity.WARNING,
        "display.diagrams.{0}: no diagram has this identifier; the options are not applied."),
    /** An image could not be rendered, for one diagram or because a renderer is not available. */
    IMAGE_NOT_RENDERED("DDDLENS-114", Severity.ERROR, Severity.ERROR, "{0}: no image was rendered: {1}"),
    /** A documentation page would replace a file dddlens did not write; the file stays: path. */
    FOREIGN_FILE_IN_TARGET("DDDLENS-116", Severity.ERROR, Severity.ERROR,
        "{0} exists and was not written by dddlens; the page was not written. Rename the file or the target folder."),
    /** The chain of a use case ends at a point that cannot be followed further: use case, type, reason. */
    USE_CASE_CHAIN_OPEN("DDDLENS-117", Severity.INFO, Severity.INFO, "Use case {0}: the chain ends at {1} ({2})."),
    /** A type with a role belongs to more than one part of the application. */
    PARTITION_AMBIGUOUS("DDDLENS-118", Severity.WARNING, Severity.ERROR,
        "{0} belongs to more than one part: {1}. Name it under classes of one part or mark a common part."),
    /** A type with a role belongs to no part of the application. */
    PARTITION_MISSING("DDDLENS-119", Severity.WARNING, Severity.ERROR, "{0} belongs to no part."),
    /** Two parts of the application use each other. */
    PARTITION_MUTUAL_DEPENDENCY("DDDLENS-120", Severity.INFO, Severity.INFO, "{0} and {1} use each other."),
    /** A type declared as concept of another system is used by no other type. */
    FOREIGN_CONCEPT_UNUSED("DDDLENS-121", Severity.WARNING, Severity.WARNING,
        "{0} is declared as concept of {1}, but no type uses it."),
    /** A declared part contains no type. */
    PARTITION_EMPTY("DDDLENS-124", Severity.WARNING, Severity.WARNING, "Part {0} contains no type."),
    /** A declared relationship between parts is not backed by any use in the code. */
    PARTITION_RELATION_UNUSED("DDDLENS-125", Severity.INFO, Severity.INFO,
        "The declared relationship from {0} to {1} is not backed by the code."),
    /** A module depends on a module further out, e.g. the domain on an adapter: module, module. */
    MODULE_DEPENDENCY_OUTWARD("DDDLENS-126", Severity.WARNING, Severity.ERROR,
        "Module {0} depends on {1} (outward)."),
    /** Two adapter modules depend on each other: module, module. */
    ADAPTER_MODULES_COUPLED("DDDLENS-127", Severity.WARNING, Severity.ERROR,
        "Adapter modules {0} and {1} depend on each other."),
    /** The domain module uses a framework: module, library with its group. */
    FRAMEWORK_IN_DOMAIN_MODULE("DDDLENS-128", Severity.WARNING, Severity.ERROR, "Domain module {0} uses {1}."),
    /** The name of a module suggests another layer than its types: module, layer of its types. */
    MODULE_NAME_MISMATCH("DDDLENS-129", Severity.INFO, Severity.INFO, "Module {0} holds mostly {1} types."),
    /** The layer of a module cannot be told; its dependencies are not checked: module, its layers. */
    MODULE_LAYER_UNDETERMINED("DDDLENS-130", Severity.INFO, Severity.INFO,
        "Module {0} is {1}; its dependencies are not checked."),
    /** An access set in the configuration matches no method of a port with an adapter: entry. */
    ACCESS_WITHOUT_METHOD("DDDLENS-131", Severity.WARNING, Severity.ERROR,
        "The access set for {0} matches no method of a port with an adapter."),
    /** An access set for a table names a table the method does not reach: entry, table. */
    ACCESS_WITHOUT_TABLE("DDDLENS-132", Severity.WARNING, Severity.ERROR,
        "The access set for {0} names table {1}, which the method does not reach."),
    /** A use case takes a query or is a query handler, yet reaches a writing access: use case. */
    USE_CASE_KIND_CONFLICT("DDDLENS-133", Severity.INFO, Severity.INFO,
        "Use case {0} takes a query or is a query handler, yet it reaches a writing access; it counts as reading."),
    /**
     * A state of the code documented with a configuration of a later state names a type this state does not have;
     * the entry is left out: type, where it is named.
     */
    CONFIGURATION_TYPE_MISSING("DDDLENS-134", Severity.INFO, Severity.INFO,
        "The configuration names {0} in {1}, which this state does not have; the entry is left out."),
    /**
     * Two extensions describe an element of the code differently; the first one counts: element, first extension,
     * other extension, first description, other description.
     */
    FACT_CONFLICT("DDDLENS-135", Severity.WARNING, Severity.ERROR,
        "Extensions {1} and {2} describe {0} differently: {3} and {4}; the description of {1} counts."),
    /**
     * A module uses a library whose technology is switched off; dddlens does not read what it means: module,
     * library, technology.
     */
    LIBRARY_WITHOUT_EXTENSION("DDDLENS-136", Severity.INFO, Severity.INFO,
        "Module {0} uses {1}, whose technology {2} is switched off; dddlens does not read its interfaces."),
    /**
     * The handovers over tables lead in a circle back to a use case already on the path: channel, path.
     */
    HANDOVER_CYCLE("DDDLENS-137", Severity.WARNING, Severity.ERROR,
        "The path to channel {0} returns to a use case already on it: {1}. The path ends there."),
    /**
     * A contract has a version dddlens does not read: source, version.
     */
    ASYNCAPI_VERSION_UNSUPPORTED("DDDLENS-138", Severity.WARNING, Severity.ERROR,
        "{0}: AsyncAPI {1} is not supported; dddlens reads 2.x from 2.0 and 3.x. The contract is ignored."),
    /**
     * A reference in a description of interfaces cannot be followed: source, reference, reason.
     */
    REFERENCE_UNRESOLVED("DDDLENS-139", Severity.WARNING, Severity.ERROR,
        "{0}: the reference {1} cannot be followed ({2}); the part it names is left out.");

    private final String code;
    private final Severity defaultSeverity;
    private final Severity strictSeverity;
    private final String pattern;

    FindingCategory(final String code, final Severity defaultSeverity, final Severity strictSeverity,
            final String pattern) {
        this.code = code;
        this.defaultSeverity = defaultSeverity;
        this.strictSeverity = strictSeverity;
        this.pattern = pattern;
    }

    /**
     * Returns the error code.
     *
     * @return the code, e.g. {@code DDDLENS-101}
     */
    public String code() {
        return code;
    }

    /**
     * Returns the severity in the given mode.
     *
     * @param strict {@code true} in strict mode
     * @return the severity
     */
    public Severity severity(final boolean strict) {
        return strict ? strictSeverity : defaultSeverity;
    }

    /**
     * Returns the English message pattern.
     *
     * @return the pattern
     */
    public String pattern() {
        return pattern;
    }
}
