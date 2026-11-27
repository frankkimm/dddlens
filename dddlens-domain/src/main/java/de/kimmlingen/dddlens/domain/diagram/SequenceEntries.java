package de.kimmlingen.dddlens.domain.diagram;

import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Use cases that get a sequence diagram: every interface with public methods that is an inbound port, or an
 * application service that no application or domain service calls (a strategy called by a handler is a building
 * block, no use case), whatever its methods take (a command, a query, plain values or nothing). An application
 * without such interfaces offers its use cases through its application service classes, which then take their
 * place. Whether a use case reads is decided from what it reaches when that is known; otherwise it reads when one of
 * its methods takes a query or when it or one of its implementations has the role {@link Role#QUERY_HANDLER}, and
 * every other use case writes. Reading use cases get a sequence diagram only when all use cases are asked for.
 */
public final class SequenceEntries {

    private static final List<Role> SERVICES = List.of(Role.APPLICATION_SERVICE, Role.DOMAIN_SERVICE,
        Role.QUERY_HANDLER);

    private final ArchitectureModel model;

    private final Map<TypeRef, Boolean> decided;

    /**
     * Creates the rule for a model whose use cases are not decided from what they reach.
     *
     * @param model the architecture model
     */
    public SequenceEntries(final ArchitectureModel model) {
        this(model, Map.of());
    }

    /**
     * Creates the rule for a model with the kinds decided from what the use cases reach.
     *
     * @param model   the architecture model
     * @param decided per use case whether it reads; use cases not named here are decided by their marks
     */
    public SequenceEntries(final ArchitectureModel model, final Map<TypeRef, Boolean> decided) {
        this.model = Objects.requireNonNull(model, "model");
        this.decided = Map.copyOf(Objects.requireNonNull(decided, "decided"));
    }

    /**
     * Returns the use cases (inbound ports and application service interfaces) that get a sequence diagram, in the
     * order of their names.
     *
     * @param allUseCases {@code true} for reading use cases as well
     * @return the ports
     */
    public List<TypeRef> useCases(final boolean allUseCases) {
        final List<TypeRef> interfaces = model.types().keySet().stream()
            .filter(type -> model.rolesOf(type).has(Role.PRIMARY_PORT)
                || model.rolesOf(type).has(Role.APPLICATION_SERVICE) && !calledByServices(type))
            .filter(this::isInterfaceWithMethods)
            .sorted()
            .toList();
        // An application with use case interfaces names its use cases through them; one without, as many layered
        // applications, offers them through its application service classes.
        final List<TypeRef> useCases = !interfaces.isEmpty() ? interfaces : model.types().keySet().stream()
            .filter(type -> model.rolesOf(type).has(Role.APPLICATION_SERVICE) && !calledByServices(type))
            .filter(this::isClassWithMethods)
            .sorted()
            .toList();
        return useCases.stream().filter(port -> allUseCases || !reads(port)).toList();
    }

    /**
     * Checks whether a use case reads: as decided from what it reaches, otherwise by its marks.
     *
     * @param port the inbound port
     * @return {@code true} if it reads
     */
    public boolean reads(final TypeRef port) {
        final Boolean known = decided.get(port);
        return known != null ? known : marked(port);
    }

    /**
     * Checks whether a use case is marked as reading: one of its public methods takes a query, or the port or one of
     * its implementations is a query handler.
     *
     * @param port the inbound port
     * @return {@code true} if it is marked as reading
     */
    public boolean marked(final TypeRef port) {
        final TypeInfo info = model.types().get(port);
        final boolean query = info != null && info.methods().stream().filter(MethodInfo::publicMethod)
            .flatMap(method -> method.parameterTypes().stream())
            .anyMatch(this::isQuery);
        return query || model.rolesOf(port).has(Role.QUERY_HANDLER) || model.types().values().stream()
            .filter(candidate -> candidate.supertypes().contains(port))
            .anyMatch(candidate -> model.rolesOf(candidate.type()).has(Role.QUERY_HANDLER));
    }

    /**
     * Checks whether a type is a query: a command whose role marks it as query.
     *
     * @param type the type
     * @return {@code true} for a query
     */
    public boolean isQuery(final TypeRef type) {
        return model.rolesOf(type).dddRole()
            .filter(role -> role.role() == Role.DOMAIN_COMMAND)
            .map(role -> role.details().query())
            .orElse(false);
    }

    /**
     * Checks whether an application or domain service calls a type: then it is a building block inside the
     * application, e.g. a strategy, and no use case called from outside. A service class that offers itself through
     * interfaces none of which is a use case, e.g. a facade for the user interface, calls from outside.
     */
    private boolean calledByServices(final TypeRef type) {
        return model.types().values().stream()
            .filter(caller -> !caller.type().equals(type) && !caller.supertypes().contains(type))
            .filter(caller -> SERVICES.stream().anyMatch(model.rolesOf(caller.type())::has))
            .filter(caller -> !facade(caller))
            .flatMap(caller -> caller.methods().stream())
            .flatMap(method -> method.calls().stream())
            .anyMatch(call -> call.owner().equals(type));
    }

    /**
     * An application service class implementing interfaces of the model, none of them a use case.
     */
    private boolean facade(final TypeInfo caller) {
        if (caller.kind() != TypeKind.CLASS || !model.rolesOf(caller.type()).has(Role.APPLICATION_SERVICE)) {
            return false;
        }
        final List<TypeRef> interfaces = caller.supertypes().stream()
            .filter(supertype -> model.types().get(supertype) != null
                && model.types().get(supertype).kind() == TypeKind.INTERFACE)
            .toList();
        return !interfaces.isEmpty() && interfaces.stream().noneMatch(supertype -> model.rolesOf(supertype)
            .has(Role.PRIMARY_PORT) || model.rolesOf(supertype).has(Role.APPLICATION_SERVICE));
    }

    private boolean isInterfaceWithMethods(final TypeRef type) {
        final TypeInfo info = model.types().get(type);
        return info != null && info.kind() == TypeKind.INTERFACE
            && info.methods().stream().anyMatch(MethodInfo::publicMethod);
    }

    private boolean isClassWithMethods(final TypeRef type) {
        final TypeInfo info = model.types().get(type);
        return info != null && info.kind() == TypeKind.CLASS
            && info.methods().stream().anyMatch(MethodInfo::publicMethod);
    }
}
