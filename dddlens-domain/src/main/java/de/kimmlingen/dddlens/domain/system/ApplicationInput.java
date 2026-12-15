package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * What the system overview knows about an application of the workspace: its architecture model, or why it was not
 * analysed.
 *
 * @param name    name of the application
 * @param model   architecture model with adapters, or {@code null} if the application was not analysed
 * @param failure reason why the application was not analysed, or {@code null}
 * @param handoverPaths paths of handovers over tables to the channels the application sends to
 */
public record ApplicationInput(String name, ArchitectureModel model, String failure,
        List<HandoverDerivation.HandoverPath> handoverPaths) {

    /**
     * Validates that exactly one of model and failure is given.
     *
     * @param name    name
     * @param model   model or {@code null}
     * @param failure failure or {@code null}
     * @param handoverPaths paths of handovers; {@code null} becomes empty
     */
    public ApplicationInput {
        Objects.requireNonNull(name, "name");
        if ((model == null) == (failure == null)) {
            throw new IllegalArgumentException("an application input has either a model or a failure");
        }
        handoverPaths = handoverPaths == null ? List.of() : List.copyOf(handoverPaths);
    }

    /**
     * Creates the input without paths of handovers.
     *
     * @param name    name
     * @param model   model or {@code null}
     * @param failure failure or {@code null}
     */
    public ApplicationInput(final String name, final ArchitectureModel model, final String failure) {
        this(name, model, failure, null);
    }

    /**
     * Input of an analysed application.
     *
     * @param name  name
     * @param model architecture model
     * @return the input
     */
    public static ApplicationInput analysed(final String name, final ArchitectureModel model) {
        return new ApplicationInput(name, Objects.requireNonNull(model, "model"), null);
    }

    /**
     * Input of an analysed application with the paths of handovers to its channels.
     *
     * @param name  name
     * @param model architecture model
     * @param paths paths of handovers
     * @return the input
     */
    public static ApplicationInput analysed(final String name, final ArchitectureModel model,
            final List<HandoverDerivation.HandoverPath> paths) {
        return new ApplicationInput(name, Objects.requireNonNull(model, "model"), null, paths);
    }

    /**
     * Input of an application that was not analysed.
     *
     * @param name    name
     * @param failure reason
     * @return the input
     */
    public static ApplicationInput notAnalysed(final String name, final String failure) {
        return new ApplicationInput(name, null, Objects.requireNonNull(failure, "failure"));
    }

    /**
     * Whether the application was analysed.
     *
     * @return {@code true} with a model
     */
    public boolean analysed() {
        return model != null;
    }

    /**
     * Interfaces the application offers: each interface an inbound adapter implements, with the operations as the
     * adapter serves them.
     *
     * @return the offered interfaces; empty if the application was not analysed
     */
    public List<OfferedInterface> offered() {
        if (model == null) {
            return List.of();
        }
        final AdapterModel adapters = model.adapters();
        final List<OfferedInterface> result = new ArrayList<>();
        for (final InboundAdapterInfo inbound : adapters.inbound()) {
            for (final TypeRef api : inbound.apis()) {
                result.add(new OfferedInterface(name, api, inbound.type(),
                    inbound.served(adapters.type(api).map(AdapterType::operations).orElse(List.of()))));
            }
            if (!inbound.endpoints().isEmpty()) {
                result.add(new OfferedInterface(name, inbound.type(), inbound.type(), inbound.endpoints(),
                    inbound.kind()));
            }
        }
        return result;
    }

    /**
     * Interfaces the application uses: each client of an outbound adapter.
     *
     * @return the clients; empty if the application was not analysed
     */
    public List<UsedInterface> clients() {
        if (model == null) {
            return List.of();
        }
        final List<UsedInterface> result = new ArrayList<>();
        for (final OutboundAdapterInfo outbound : model.adapters().outbound()) {
            outbound.collaborators().stream().filter(ClientUse.class::isInstance).map(ClientUse.class::cast)
                .forEach(client -> result.add(used(client, outbound.type())));
        }
        model.adapters().clients().forEach(client -> result.add(used(client, client.client())));
        return result;
    }

    private UsedInterface used(final ClientUse client, final TypeRef adapter) {
        return new UsedInterface(name, client.client(), adapter, client.operations(),
            client.models().stream().map(ModelUse::model).distinct().toList(), client.target(), client.name(),
            client.resilience(), client.configKey());
    }
}
