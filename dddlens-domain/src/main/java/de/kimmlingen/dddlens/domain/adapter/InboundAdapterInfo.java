package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Inbound adapter: takes calls from outside and calls the application.
 *
 * @param type          the adapter
 * @param apis          interfaces of the application the adapter implements and thereby offers
 * @param services      application services and inbound ports the adapter calls, in field order
 * @param requestModels API models in the parameters of the public methods of the adapter
 * @param mappers       mappers the adapter uses, in field order
 * @param typePath      HTTP path the adapter class declares itself; it replaces the type path of the offered
 *                      interfaces. {@code null} if the class declares none
 * @param endpoints     HTTP endpoints the adapter declares itself, without those already offered through
 *                      {@code apis}
 * @param kind          {@link InterfaceKind#REST} as soon as one of its own endpoints serves programs,
 *                      {@link InterfaceKind#WEB} if all serve pages, otherwise {@link InterfaceKind#JAVA_API}
 * @param received      message channels the adapter receives from, sorted
 */
public record InboundAdapterInfo(TypeRef type, List<TypeRef> apis, List<ServiceCall> services,
        List<TypeRef> requestModels, List<TypeRef> mappers, String typePath, List<Operation> endpoints,
        InterfaceKind kind, List<MessageChannel> received) {

    /**
     * Validates the components and copies the lists; without kind it follows from the endpoints.
     *
     * @param type          the adapter
     * @param apis          offered interfaces; {@code null} becomes empty
     * @param services      called services; {@code null} becomes empty
     * @param requestModels request models; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param typePath      own HTTP path of the class or {@code null}
     * @param endpoints     own endpoints; {@code null} becomes empty
     * @param kind          kind or {@code null}
     * @param received      received channels; {@code null} becomes empty
     */
    public InboundAdapterInfo {
        Objects.requireNonNull(type, "type");
        apis = apis == null ? List.of() : List.copyOf(apis);
        services = services == null ? List.of() : List.copyOf(services);
        requestModels = requestModels == null ? List.of() : List.copyOf(requestModels);
        mappers = mappers == null ? List.of() : List.copyOf(mappers);
        endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
        received = received == null ? List.of() : received.stream().sorted().toList();
        kind = kind == null ? kindOf(endpoints) : kind;
    }

    /**
     * Creates an inbound adapter without own endpoints and channels.
     *
     * @param type          the adapter
     * @param apis          offered interfaces; {@code null} becomes empty
     * @param services      called services; {@code null} becomes empty
     * @param requestModels request models; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     * @param typePath      own HTTP path of the class or {@code null}
     */
    public InboundAdapterInfo(final TypeRef type, final List<TypeRef> apis, final List<ServiceCall> services,
            final List<TypeRef> requestModels, final List<TypeRef> mappers, final String typePath) {
        this(type, apis, services, requestModels, mappers, typePath, null, null, null);
    }

    /**
     * Kind of an adapter with these own endpoints.
     *
     * @param endpoints own endpoints
     * @return REST if one serves programs, WEB if all serve pages, JAVA_API without endpoints
     */
    public static InterfaceKind kindOf(final List<Operation> endpoints) {
        final List<HttpEndpoint> http = endpoints == null ? List.of()
            : endpoints.stream().map(Operation::http).filter(Objects::nonNull).toList();
        if (http.isEmpty()) {
            return InterfaceKind.JAVA_API;
        }
        return http.stream().anyMatch(endpoint -> !endpoint.page()) ? InterfaceKind.REST : InterfaceKind.WEB;
    }

    /**
     * Creates an inbound adapter without own HTTP path.
     *
     * @param type          the adapter
     * @param apis          offered interfaces; {@code null} becomes empty
     * @param services      called services; {@code null} becomes empty
     * @param requestModels request models; {@code null} becomes empty
     * @param mappers       mappers; {@code null} becomes empty
     */
    public InboundAdapterInfo(final TypeRef type, final List<TypeRef> apis, final List<ServiceCall> services,
            final List<TypeRef> requestModels, final List<TypeRef> mappers) {
        this(type, apis, services, requestModels, mappers, null, null, null, null);
    }

    /**
     * The operations of an offered interface as this adapter serves them: with its own HTTP path, if it declares one.
     *
     * @param declared operations as declared on the interface
     * @return the operations the adapter serves
     */
    public List<Operation> served(final List<Operation> declared) {
        return typePath == null ? declared : declared.stream().map(operation -> operation.withTypePath(typePath))
            .toList();
    }

    /**
     * The same adapter with other own endpoints; the kind stays.
     *
     * @param own the own endpoints
     * @return the adapter with them
     */
    public InboundAdapterInfo withEndpoints(final List<Operation> own) {
        return new InboundAdapterInfo(type, apis, services, requestModels, mappers, typePath, own, kind, received);
    }

    /**
     * Service called by an inbound adapter.
     *
     * @param service   the service or inbound port
     * @param signature types of the application in the operations of the service, per operation the parameters
     *                  before the result
     */
    public record ServiceCall(TypeRef service, List<SignatureType> signature) {

        /**
         * Validates the components and copies the list.
         *
         * @param service   the service
         * @param signature signature types; {@code null} becomes empty
         */
        public ServiceCall {
            Objects.requireNonNull(service, "service");
            signature = signature == null ? List.of() : List.copyOf(signature);
        }
    }

    /**
     * Type of the application in the signature of an operation.
     *
     * @param direction parameter or result
     * @param type      the type
     */
    public record SignatureType(Direction direction, TypeRef type) {

        /**
         * Validates the components.
         *
         * @param direction direction
         * @param type      the type
         */
        public SignatureType {
            Objects.requireNonNull(direction, "direction");
            Objects.requireNonNull(type, "type");
        }
    }
}
