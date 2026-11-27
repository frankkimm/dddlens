package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.AdapterType;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.InboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ClientUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.Collaborator;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.MapperUse;
import de.kimmlingen.dddlens.domain.adapter.OutboundAdapterInfo.ModelUse;
import de.kimmlingen.dddlens.domain.adapter.Direction;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.ArtifactCoordinate;
import de.kimmlingen.dddlens.domain.workspace.OutputLocation;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Models of two applications for the tests of the system overview: {@code order} offers {@code OrdersApi} and calls
 * {@code PaymentApi} of {@code payment} through {@code PaymentRestClient}, translating with a mapper;
 * {@code payment} offers {@code PaymentApi} and calls a bank through {@code BankRestClient}, passing the bank model
 * into its port.
 */
final class SystemFixtures {

    static final Path ROOT = Path.of("/docs").toAbsolutePath();

    static final TypeRef ORDERS_API = TypeRef.of("com.example.order.api.OrdersApi");
    static final TypeRef ORDERS_CONTROLLER = TypeRef.of("com.example.order.adapter.in.OrdersController");
    static final TypeRef PAYMENT_CLIENT = TypeRef.of("com.example.order.adapter.out.PaymentRestClient");
    static final TypeRef PAYMENT_CLIENT_ADAPTER = TypeRef.of("com.example.order.adapter.out.PaymentClientAdapter");
    static final TypeRef PAYMENT_PORT = TypeRef.of("com.example.order.application.PaymentPort");
    static final TypeRef PAYMENT_REQUEST = TypeRef.of("com.example.order.client.PaymentRequest");
    static final TypeRef PAYMENT_MAPPER = TypeRef.of("com.example.order.adapter.out.PaymentMapper");
    static final TypeRef PAYMENT_RESULT = TypeRef.of("com.example.order.domain.PaymentResult");

    static final TypeRef PAYMENT_API = TypeRef.of("com.example.payment.api.PaymentApi");
    static final TypeRef PAYMENTS_CONTROLLER = TypeRef.of("com.example.payment.adapter.in.PaymentsController");
    static final TypeRef BANK_CLIENT = TypeRef.of("com.example.payment.adapter.out.BankRestClient");
    static final TypeRef BANK_ADAPTER = TypeRef.of("com.example.payment.adapter.out.BankAdapter");
    static final TypeRef BANK_PORT = TypeRef.of("com.example.payment.application.BankPort");
    static final TypeRef TRANSFER = TypeRef.of("com.example.payment.client.Transfer");

    private SystemFixtures() {
    }

    static Operation op(final String name, final String method, final String typePath, final String methodPath) {
        return new Operation(name, "Object", List.of(), new HttpEndpoint(method, typePath, methodPath));
    }

    static ArchitectureModel order() {
        return model(
            List.of(api(ORDERS_API, op("placeOrder", "POST", "/orders", ""), op("getOrder", "GET", "/orders", "{id}"))),
            List.of(new InboundAdapterInfo(ORDERS_CONTROLLER, List.of(ORDERS_API), null, null, null)),
            List.of(outbound(PAYMENT_CLIENT_ADAPTER, PAYMENT_PORT, client(PAYMENT_CLIENT, PAYMENT_REQUEST,
                op("pay", "POST", "/payments", "")), new MapperUse(PAYMENT_MAPPER))),
            port(PAYMENT_PORT, new MethodInfo("pay", List.of(TypeRef.of("com.example.order.domain.Order")),
                PAYMENT_RESULT, List.of())));
    }

    static ArchitectureModel payment() {
        return model(
            List.of(api(PAYMENT_API, op("pay", "POST", "/payments", ""))),
            List.of(new InboundAdapterInfo(PAYMENTS_CONTROLLER, List.of(PAYMENT_API), null, null, null)),
            List.of(outbound(BANK_ADAPTER, BANK_PORT, client(BANK_CLIENT, TRANSFER,
                op("transfer", "POST", "/transfers", "")))),
            port(BANK_PORT, new MethodInfo("transfer", List.of(TRANSFER), TypeRef.of("void"), List.of())));
    }

    static ArchitectureModel model(final List<AdapterType> types, final List<InboundAdapterInfo> inbound,
            final List<OutboundAdapterInfo> outbound, final TypeInfo... ports) {
        final TreeMap<TypeRef, TypeInfo> infos = new TreeMap<>();
        for (final TypeInfo port : ports) {
            infos.put(port.type(), port);
        }
        return new ArchitectureModel(infos, new TreeMap<>(), null, null, null,
            new AdapterModel(null, types, inbound, outbound, null, null, null));
    }

    static AdapterType api(final TypeRef type, final Operation... operations) {
        return new AdapterType(type, type.simpleName(), true, false, false, false, null, null, List.of(operations));
    }

    static ClientUse client(final TypeRef client, final TypeRef model, final Operation... operations) {
        return new ClientUse(client, List.of(operations), List.of(new ModelUse(model, Direction.INPUT)));
    }

    static OutboundAdapterInfo outbound(final TypeRef adapter, final TypeRef port, final Collaborator... used) {
        return new OutboundAdapterInfo(adapter, false, List.of(port), List.of(used), null);
    }

    static TypeInfo port(final TypeRef type, final MethodInfo... methods) {
        return new TypeInfo(type, TypeKind.INTERFACE, new TreeSet<>(), new TreeMap<>(), List.of(),
            new ArrayList<>(List.of(methods)), new TreeSet<>(), null);
    }

    static Application application(final String name) {
        return application(name, null);
    }

    static Application application(final String name, final String prefix) {
        return new Application(name, "1", List.of(ArtifactCoordinate.parse("g:" + name)), null,
            ROOT.resolve(name).resolve("dddlens.yaml"), new OutputLocation(ROOT.resolve(name), false), null, false,
            prefix);
    }

    static Workspace workspace(final List<ExternalSystem> externals, final List<DeclaredRelation> relations,
            final Application... applications) {
        return new Workspace(ROOT.resolve("dddlens-workspace.yaml"), List.of(applications), null, externals,
            relations);
    }
}
