package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.DurationText;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.deployment.ResourceTreeDrawing;
import de.kimmlingen.dddlens.domain.system.ProcessEnvironments;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The deliveries and the catalogue in the export of the system: the records of the domain as they are, the concept of
 * a resource with its kind in {@code type}, durations as text, and with them the drawings of the trees, so that
 * pages and the web UI draw without the extensions that read the deliveries.
 */
final class DeploymentJson {

    private static final ObjectMapper MAPPER = mapper();

    private DeploymentJson() {
    }

    /** Lets Jackson write and read the concepts with their kind, without annotations in the domain. */
    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
    @JsonSubTypes({@JsonSubTypes.Type(value = ResourceConcept.Workload.class, name = "workload"),
        @JsonSubTypes.Type(value = ResourceConcept.ServiceEndpoint.class, name = "service"),
        @JsonSubTypes.Type(value = ResourceConcept.Access.class, name = "access"),
        @JsonSubTypes.Type(value = ResourceConcept.ConfigSource.class, name = "configuration"),
        @JsonSubTypes.Type(value = ResourceConcept.SecretRef.class, name = "secret"),
        @JsonSubTypes.Type(value = ResourceConcept.NetworkRule.class, name = "network-rule"),
        @JsonSubTypes.Type(value = ResourceConcept.CallPermission.class, name = "call-permission"),
        @JsonSubTypes.Type(value = ResourceConcept.ExternalAccess.class, name = "external-access"),
        @JsonSubTypes.Type(value = ResourceConcept.ConnectionRule.class, name = "connection-rule"),
        @JsonSubTypes.Type(value = ResourceConcept.Storage.class, name = "storage"),
        @JsonSubTypes.Type(value = ResourceConcept.Scaling.class, name = "scaling"),
        @JsonSubTypes.Type(value = ResourceConcept.Described.class, name = "described")})
    private interface ConceptMixIn {
    }

    private static ObjectMapper mapper() {
        final SimpleModule durations = new SimpleModule();
        durations.addSerializer(Duration.class, new JsonSerializer<>() {
            @Override
            public void serialize(final Duration value, final JsonGenerator generator,
                    final SerializerProvider provider) throws IOException {
                generator.writeString(DurationText.of(value));
            }
        });
        durations.addDeserializer(Duration.class, new JsonDeserializer<>() {
            @Override
            public Duration deserialize(final JsonParser parser, final DeserializationContext context)
                    throws IOException {
                return DurationText.parse(parser.getValueAsString());
            }
        });
        return new ObjectMapper().registerModule(durations)
            .addMixIn(ResourceConcept.class, ConceptMixIn.class)
            .setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    /**
     * Returns the section {@code deployment}, with the drawing of each tree.
     *
     * @param system the system
     * @return the section as a tree of maps and lists
     */
    static Object deployment(final SystemModel system) {
        final DeploymentModel model = system.deployment();
        @SuppressWarnings("unchecked")
        final Map<String, Object> result = MAPPER.convertValue(model, LinkedHashMap.class);
        final List<ResourceTreeDrawing> trees = new ArrayList<>();
        for (final DeploymentModel.Placement placement : model.placements()) {
            trees.add(ResourceTreeDrawing.of(model, placement.environment(), placement.application(),
                system.findings(), ProcessEnvironments.processes(system.processLinks(), placement.application())));
        }
        // each delivery names the processes it contains: those of the applications it delivers
        if (result.get("deliveries") instanceof List<?> deliveries) {
            for (int i = 0; i < deliveries.size() && i < model.deliveries().size(); i++) {
                if (deliveries.get(i) instanceof Map<?, ?> delivery) {
                    final List<String> keys = model.deliveries().get(i).applications().stream()
                        .flatMap(application -> ProcessEnvironments.processes(system.processLinks(), application)
                            .keySet().stream()).toList();
                    @SuppressWarnings("unchecked")
                    final Map<String, Object> fields = (Map<String, Object>) delivery;
                    fields.put("processes", keys);
                }
            }
        }
        result.put("trees", MAPPER.convertValue(trees, List.class));
        return result;
    }

    /**
     * Returns the section {@code catalog}.
     *
     * @param catalog the catalogue
     * @return the section as a tree of maps and lists
     */
    static Object catalog(final Catalog catalog) {
        return MAPPER.convertValue(catalog, LinkedHashMap.class);
    }

    /**
     * Reads the section {@code deployment}.
     *
     * @param node the section; missing for none
     * @return the deliveries; {@link DeploymentModel#NONE} without the section
     */
    static DeploymentModel deployment(final JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? DeploymentModel.NONE
            : MAPPER.convertValue(node, DeploymentModel.class);
    }

    /**
     * Reads the drawings of the trees of the section {@code deployment}.
     *
     * @param node the section
     * @return the drawings; empty without the section
     */
    static List<ResourceTreeDrawing> trees(final JsonNode node) {
        final List<ResourceTreeDrawing> result = new ArrayList<>();
        if (node != null && node.path("trees").isArray()) {
            node.path("trees").forEach(tree -> result.add(MAPPER.convertValue(tree, ResourceTreeDrawing.class)));
        }
        return result;
    }

    /**
     * Reads the section {@code catalog}.
     *
     * @param node the section; missing for none
     * @return the catalogue; {@link Catalog#NONE} without the section
     */
    static Catalog catalog(final JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() ? Catalog.NONE
            : MAPPER.convertValue(node, Catalog.class);
    }
}
