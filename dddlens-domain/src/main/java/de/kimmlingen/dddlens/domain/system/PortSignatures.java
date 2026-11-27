package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Looks at the ports an outbound adapter implements: which models of a used interface appear in their signatures.
 * Shared by the rules for relationship kinds.
 */
final class PortSignatures {

    private PortSignatures() {
    }

    /**
     * The outbound adapter that uses a client.
     *
     * @param client the client
     * @param model  model of the using application
     * @return the adapter, if the model knows it
     */
    static Optional<OutboundAdapterInfo> adapter(final UsedInterface client, final ArchitectureModel model) {
        return model.adapters().outbound().stream().filter(adapter -> adapter.type().equals(client.adapter()))
            .findFirst();
    }

    /**
     * Ports of the adapter whose types the model describes.
     *
     * @param adapter the adapter
     * @param model   the model
     * @return the described ports
     */
    static List<TypeInfo> ports(final OutboundAdapterInfo adapter, final ArchitectureModel model) {
        return adapter.ports().stream().map(port -> model.types().get(port)).filter(info -> info != null).toList();
    }

    /**
     * Uses of models of the client in the signatures of the ports, as texts {@code Port.method uses Model}.
     *
     * @param client the client
     * @param ports  the ports
     * @return the uses; empty if no model appears
     */
    static List<String> modelUses(final UsedInterface client, final List<TypeInfo> ports) {
        final List<String> uses = new ArrayList<>();
        for (final TypeInfo port : ports) {
            for (final MethodInfo method : port.methods()) {
                for (final TypeRef model : client.models()) {
                    if (appears(model, method)) {
                        uses.add(port.type().simpleName() + "." + method.name() + " uses " + model.simpleName());
                    }
                }
            }
        }
        return uses.stream().distinct().sorted().toList();
    }

    private static boolean appears(final TypeRef model, final MethodInfo method) {
        if (model.equals(method.returnType()) || method.parameterTypes().contains(model)) {
            return true;
        }
        final String declared = method.declaredReturnType();
        return declared != null
            && Pattern.compile("(^|[^\\w.$])(" + Pattern.quote(model.qualifiedName()) + "|"
                + Pattern.quote(model.simpleName()) + ")([^\\w$]|$)").matcher(declared).find();
    }
}
