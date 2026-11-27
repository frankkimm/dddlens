package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.InterfaceKind;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Interface an application offers: implemented by one of its inbound adapters, or the HTTP endpoints an inbound
 * adapter declares itself.
 *
 * @param application name of the offering application
 * @param type        the interface; for endpoints of the adapter itself the adapter
 * @param adapter     the inbound adapter that implements it
 * @param operations  operations as the adapter serves them, with HTTP endpoints where declared
 * @param kind        {@link InterfaceKind#JAVA_API}, {@link InterfaceKind#REST} or {@link InterfaceKind#WEB}
 */
public record OfferedInterface(String application, TypeRef type, TypeRef adapter, List<Operation> operations,
        InterfaceKind kind) {

    /**
     * Validates the components and copies the list.
     *
     * @param application application
     * @param type        interface
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     * @param kind        kind; {@code null} becomes {@link InterfaceKind#JAVA_API}
     */
    public OfferedInterface {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(adapter, "adapter");
        operations = operations == null ? List.of() : List.copyOf(operations);
        kind = kind == null ? InterfaceKind.JAVA_API : kind;
    }

    /**
     * Creates an offered Java interface.
     *
     * @param application application
     * @param type        interface
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     */
    public OfferedInterface(final String application, final TypeRef type, final TypeRef adapter,
            final List<Operation> operations) {
        this(application, type, adapter, operations, InterfaceKind.JAVA_API);
    }
}
