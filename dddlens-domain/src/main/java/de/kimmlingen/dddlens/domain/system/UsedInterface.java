package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.ClientResilience;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Interface an application uses: a client of one of its adapters.
 *
 * @param application name of the using application
 * @param client      the client
 * @param adapter     the adapter that uses the client; the client itself if it calls over HTTP on its own
 * @param operations  operations of the client, with HTTP endpoints where declared
 * @param models      models of the used interface in the operations of the client
 * @param target      address or configuration key of the partner system from the code, or {@code null}
 * @param name        name of the partner system the client declares, or {@code null}; a client with name or
 *                    target that matches nothing stands for a partner system of its own
 * @param resilience  what the client does itself when a call fails or takes long
 * @param configKey   key under which the configuration names the partner system, or {@code null}; it names the
 *                    partner in findings only and does not make the client a partner system of its own
 */
public record UsedInterface(String application, TypeRef client, TypeRef adapter, List<Operation> operations,
        List<TypeRef> models, String target, String name, ClientResilience resilience, String configKey) {

    /**
     * Validates the components and copies the lists.
     *
     * @param application application
     * @param client      client
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     * @param models      models; {@code null} becomes empty
     * @param target      target or {@code null}
     * @param name        name or {@code null}
     * @param resilience  resilience; {@code null} becomes {@link ClientResilience#NONE}
     * @param configKey   configuration key or {@code null}
     */
    public UsedInterface {
        Objects.requireNonNull(application, "application");
        Objects.requireNonNull(client, "client");
        Objects.requireNonNull(adapter, "adapter");
        operations = operations == null ? List.of() : List.copyOf(operations);
        models = models == null ? List.of() : List.copyOf(models);
        resilience = resilience == null ? ClientResilience.NONE : resilience;
    }

    /**
     * Creates a used interface without configuration key.
     *
     * @param application application
     * @param client      client
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     * @param models      models; {@code null} becomes empty
     * @param target      target or {@code null}
     * @param name        name or {@code null}
     * @param resilience  resilience or {@code null}
     */
    public UsedInterface(final String application, final TypeRef client, final TypeRef adapter,
            final List<Operation> operations, final List<TypeRef> models, final String target, final String name,
            final ClientResilience resilience) {
        this(application, client, adapter, operations, models, target, name, resilience, null);
    }

    /**
     * Creates a used interface whose resilience is not known.
     *
     * @param application application
     * @param client      client
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     * @param models      models; {@code null} becomes empty
     * @param target      target or {@code null}
     * @param name        name or {@code null}
     */
    public UsedInterface(final String application, final TypeRef client, final TypeRef adapter,
            final List<Operation> operations, final List<TypeRef> models, final String target, final String name) {
        this(application, client, adapter, operations, models, target, name, null, null);
    }

    /**
     * Creates a used interface without target and name.
     *
     * @param application application
     * @param client      client
     * @param adapter     adapter
     * @param operations  operations; {@code null} becomes empty
     * @param models      models; {@code null} becomes empty
     */
    public UsedInterface(final String application, final TypeRef client, final TypeRef adapter,
            final List<Operation> operations, final List<TypeRef> models) {
        this(application, client, adapter, operations, models, null, null);
    }

    /**
     * Whether at least one operation declares an HTTP endpoint.
     *
     * @return {@code true} if the client can be matched by paths
     */
    public boolean hasEndpoints() {
        return operations.stream().anyMatch(operation -> operation.http() != null);
    }

    /**
     * Whether the client stands for a partner system of its own when it matches nothing: it declares a name or
     * names a target. Clients without either keep an open end.
     *
     * @return {@code true} with name or target
     */
    public boolean ownPartner() {
        return name != null || target != null;
    }

    /**
     * Name of the partner system the client stands for when it matches nothing: the target without path (scheme,
     * host and port of an address, or the leading configuration placeholder), else the declared name, else the
     * simple name of the client.
     *
     * @return the name
     */
    public String partnerName() {
        if (target != null) {
            return system(target);
        }
        return name != null ? name : client.simpleName();
    }

    /**
     * The part of an address that names the system: {@code http://routing:8080/routes} gives
     * {@code http://routing:8080}, {@code ${routing.url}/routes} gives {@code ${routing.url}}; other texts stay.
     *
     * @param address the address
     * @return the name of the system
     */
    static String system(final String address) {
        final int scheme = address.indexOf("://");
        if (scheme > 0) {
            final int path = address.indexOf('/', scheme + 3);
            return path < 0 ? address : address.substring(0, path);
        }
        if (address.startsWith("${")) {
            final int end = address.indexOf('}');
            return end < 0 ? address : address.substring(0, end + 1);
        }
        return address;
    }

    /**
     * Whether the client has this name: simple or qualified.
     *
     * @param candidate the name
     * @return {@code true} if it matches
     */
    public boolean named(final String candidate) {
        return client.qualifiedName().equals(candidate) || client.simpleName().equals(candidate);
    }
}
