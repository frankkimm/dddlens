package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel.Technology;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Names of the annotations and types of the frameworks whose interfaces dddlens recognises: Spring MVC, Jakarta REST
 * (JAX-RS, also {@code javax}), Feign, the HTTP clients of Spring and Jakarta REST, MicroProfile REST Client, JMS
 * (also through Spring), Kafka, RabbitMQ, JPA, Spring Data, Panache and MyBatis. The readers ask this catalog
 * instead of naming frameworks themselves; nothing is loaded, the names are compared as text.
 */
final class FrameworkCatalog {

    // ------------------------------------------------------------------------------------------- Spring MVC

    /** Package of the Spring MVC annotations. */
    static final String SPRING_WEB = "org.springframework.web.bind.annotation.";

    /** Controller that returns data. */
    static final String REST_CONTROLLER = SPRING_WEB + "RestController";

    /** Controller that returns views, unless a method answers with data. */
    static final String CONTROLLER = "org.springframework.stereotype.Controller";

    /** Marks a method or controller whose results are the body of the response. */
    static final String RESPONSE_BODY = SPRING_WEB + "ResponseBody";

    /** Mapping with explicit HTTP methods, or all methods without. */
    static final String REQUEST_MAPPING = SPRING_WEB + "RequestMapping";

    /** Mapping annotations with their HTTP method. */
    static final Map<String, String> METHOD_MAPPINGS = Map.of(SPRING_WEB + "GetMapping", "GET",
        SPRING_WEB + "PostMapping", "POST", SPRING_WEB + "PutMapping", "PUT", SPRING_WEB + "DeleteMapping",
        "DELETE", SPRING_WEB + "PatchMapping", "PATCH");

    /** Result types that are data, not views. */
    static final Set<String> DATA_RESULTS = Set.of("org.springframework.http.ResponseEntity",
        "org.springframework.http.HttpEntity");

    /** Result types that are views. */
    static final Set<String> VIEW_RESULTS = Set.of("java.lang.String", "void",
        "org.springframework.web.servlet.ModelAndView", "org.springframework.web.servlet.View");

    // ---------------------------------------------------------------------------------------------- JAX-RS

    /** Namespaces of Jakarta REST. */
    static final List<String> JAX_RS = List.of("jakarta.ws.rs.", "javax.ws.rs.");

    // ----------------------------------------------------------------------------------------- HTTP clients

    /** Declarative clients of Spring Cloud OpenFeign, old and new package. */
    static final List<String> FEIGN_CLIENTS = List.of("org.springframework.cloud.openfeign.FeignClient",
        "org.springframework.cloud.netflix.feign.FeignClient");

    /** Declarative clients of MicroProfile. */
    static final String MICROPROFILE_CLIENT = "org.eclipse.microprofile.rest.client.inject.RegisterRestClient";

    /** Types whose methods call over HTTP, as prefix of the internal name; nested types are included. */
    static final List<String> HTTP_CLIENTS = List.of("org/springframework/web/client/RestTemplate",
        "org/springframework/web/client/RestOperations", "org/springframework/web/client/RestClient",
        "org/springframework/web/reactive/function/client/WebClient", "jakarta/ws/rs/client/", "javax/ws/rs/client/");

    /** Builders that set the base address of an HTTP client: type prefix and method. */
    static final Map<String, Set<String>> BASE_ADDRESSES = Map.of(
        "org/springframework/web/reactive/function/client/WebClient", Set.of("baseUrl", "create"),
        "org/springframework/web/client/RestClient", Set.of("baseUrl", "create"),
        "org/springframework/boot/web/client/RestTemplateBuilder", Set.of("rootUri"));

    /** Methods of {@code RestTemplate} with the HTTP method they call. */
    static final Map<String, String> REST_TEMPLATE_METHODS = Map.ofEntries(Map.entry("getForObject", "GET"),
        Map.entry("getForEntity", "GET"), Map.entry("postForObject", "POST"), Map.entry("postForEntity", "POST"),
        Map.entry("postForLocation", "POST"), Map.entry("put", "PUT"), Map.entry("delete", "DELETE"),
        Map.entry("patchForObject", "PATCH"), Map.entry("headForHeaders", "HEAD"),
        Map.entry("optionsForAllow", "OPTIONS"), Map.entry("exchange", "ANY"), Map.entry("execute", "ANY"));

    /** Methods of fluent clients (WebClient, RestClient, Jakarta REST) that name the HTTP method. */
    static final Map<String, String> FLUENT_METHODS = Map.of("get", "GET", "post", "POST", "put", "PUT",
        "delete", "DELETE", "patch", "PATCH", "head", "HEAD", "options", "OPTIONS");

    /** Internal name of the enumeration of HTTP methods of Spring. */
    static final String HTTP_METHOD = "org/springframework/http/HttpMethod";

    // -------------------------------------------------------------------------------------------- messaging

    /** Listener annotations on methods: annotation, property with the destination, technology. */
    static final List<Listener> LISTENERS = List.of(
        new Listener("org.springframework.jms.annotation.JmsListener", "destination", Technology.JMS),
        new Listener("org.springframework.kafka.annotation.KafkaListener", "topics", Technology.KAFKA),
        new Listener("org.springframework.amqp.rabbit.annotation.RabbitListener", "queues", Technology.RABBIT));

    /** Message driven beans. */
    static final List<String> MESSAGE_DRIVEN = List.of("jakarta.ejb.MessageDriven", "javax.ejb.MessageDriven");

    /** Properties of a message driven bean that name its destination, in order of preference. */
    static final List<String> ACTIVATION_DESTINATIONS = List.of("destinationLookup", "destination",
        "destinationName");

    /** Senders: type prefix of the internal name, technology and sending methods. */
    static final List<Sender> SENDERS = List.of(
        new Sender("org/springframework/jms/core/JmsTemplate", Technology.JMS,
            Set.of("send", "convertAndSend", "sendAndReceive", "convertSendAndReceive")),
        new Sender("org/springframework/jms/core/JmsOperations", Technology.JMS,
            Set.of("send", "convertAndSend", "sendAndReceive", "convertSendAndReceive")),
        new Sender("jakarta/jms/JMSProducer", Technology.JMS, Set.of("send")),
        new Sender("javax/jms/JMSProducer", Technology.JMS, Set.of("send")),
        new Sender("jakarta/jms/MessageProducer", Technology.JMS, Set.of("send")),
        new Sender("javax/jms/MessageProducer", Technology.JMS, Set.of("send")),
        new Sender("org/springframework/kafka/core/KafkaTemplate", Technology.KAFKA, Set.of("send")),
        new Sender("org/springframework/kafka/core/KafkaOperations", Technology.KAFKA, Set.of("send")),
        new Sender("org/apache/kafka/clients/producer/", Technology.KAFKA, Set.of("send")),
        new Sender("org/springframework/amqp/rabbit/core/RabbitTemplate", Technology.RABBIT,
            Set.of("send", "convertAndSend", "convertSendAndReceive")),
        new Sender("org/springframework/amqp/core/AmqpTemplate", Technology.RABBIT,
            Set.of("send", "convertAndSend", "convertSendAndReceive")),
        new Sender("org/springframework/amqp/rabbit/core/RabbitOperations", Technology.RABBIT,
            Set.of("send", "convertAndSend", "convertSendAndReceive")));

    /** Annotations of injected resources such as queues, with the properties that name them. */
    static final List<String> RESOURCES = List.of("jakarta.annotation.Resource", "javax.annotation.Resource");

    /** Properties of an injected resource that name it, in order of preference. */
    static final List<String> RESOURCE_NAMES = List.of("lookup", "mappedName", "name");

    /** Annotation of Spring that injects a configuration value. */
    static final String VALUE = "org.springframework.beans.factory.annotation.Value";

    /** Annotation of MicroProfile Config that injects a configuration value. */
    static final String CONFIG_PROPERTY = "org.eclipse.microprofile.config.inject.ConfigProperty";

    // --------------------------------------------------------------------------------------------- database

    /** Persistence types. */
    static final List<String> ENTITIES = List.of("jakarta.persistence.Entity", "javax.persistence.Entity");

    /** Supertypes of repositories with their kind of access, as prefix of the binary name. */
    static final Map<String, Access> REPOSITORIES = Map.of(
        "org.springframework.data.repository.Repository", Access.SPRING_DATA,
        "io.quarkus.hibernate.orm.panache.", Access.PANACHE,
        "io.quarkus.mongodb.panache.", Access.PANACHE);

    /** Annotation that declares a Spring Data repository without supertype. */
    static final String REPOSITORY_DEFINITION = "org.springframework.data.repository.RepositoryDefinition";

    /** Mapper of MyBatis. */
    static final String MYBATIS_MAPPER = "org.apache.ibatis.annotations.Mapper";

    /** Package of the statement annotations of MyBatis. */
    static final String MYBATIS_ANNOTATIONS = "org.apache.ibatis.annotations.";

    /** Statement annotations of MyBatis. */
    static final Set<String> MYBATIS_STATEMENTS = Set.of("Select", "Insert", "Update", "Delete", "SelectProvider",
        "InsertProvider", "UpdateProvider", "DeleteProvider");

    private FrameworkCatalog() {
    }

    /**
     * Checks whether a type is one dddlens recognises interfaces by: an annotation of a controller, resource,
     * mapping, declared client or listener, or a client or template of HTTP or messaging.
     *
     * @param name binary or simple name, as a compiler reports a missing type
     * @return {@code true} for such a type
     */
    static boolean recognisesInterfaces(final String name) {
        final java.util.Set<String> names = new java.util.HashSet<>();
        names.add(REST_CONTROLLER);
        names.add(CONTROLLER);
        names.add(REQUEST_MAPPING);
        names.add(RESPONSE_BODY);
        names.addAll(METHOD_MAPPINGS.keySet());
        JAX_RS.forEach(namespace -> names.add(namespace + "Path"));
        names.addAll(FEIGN_CLIENTS);
        names.add(MICROPROFILE_CLIENT);
        LISTENERS.forEach(listener -> names.add(listener.annotation()));
        names.addAll(MESSAGE_DRIVEN);
        HTTP_CLIENTS.stream().filter(prefix -> !prefix.endsWith("/")).forEach(type -> names.add(type.replace('/',
            '.')));
        SENDERS.stream().map(Sender::type).filter(prefix -> !prefix.endsWith("/")).forEach(type -> names.add(type
            .replace('/', '.')));
        return names.contains(name) || names.stream().anyMatch(known -> known.endsWith("." + name));
    }

    /**
     * Checks whether an internal type name belongs to one of the prefixes.
     *
     * @param internalName internal name as in the bytecode, e.g. {@code org/springframework/web/client/RestTemplate}
     * @param prefixes     prefixes
     * @return {@code true} if one matches
     */
    static boolean startsWithAny(final String internalName, final List<String> prefixes) {
        return prefixes.stream().anyMatch(internalName::startsWith);
    }

    /**
     * Listener annotation of a messaging framework.
     *
     * @param annotation  binary name of the annotation
     * @param destination property that names the destination
     * @param technology  technology
     */
    record Listener(String annotation, String destination, Technology technology) {
    }

    /**
     * Type that sends messages.
     *
     * @param type       prefix of the internal name
     * @param technology technology
     * @param methods    sending methods
     */
    record Sender(String type, Technology technology, Set<String> methods) {
    }
}
