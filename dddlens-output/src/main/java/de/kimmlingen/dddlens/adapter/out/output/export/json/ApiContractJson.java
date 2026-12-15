package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.JsonNode;
import de.kimmlingen.dddlens.domain.api.ApiEndpoint;
import de.kimmlingen.dddlens.domain.api.ApiOperation;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractDeviation;
import de.kimmlingen.dddlens.domain.system.ContractOrigin;
import de.kimmlingen.dddlens.domain.system.ContractProvider;
import de.kimmlingen.dddlens.domain.system.ContractUser;
import de.kimmlingen.dddlens.domain.system.DeviationKind;
import de.kimmlingen.dddlens.domain.system.MatchStage;
import de.kimmlingen.dddlens.domain.system.OperationEndpoint;
import de.kimmlingen.dddlens.domain.system.UseVia;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the contracts of HTTP operations of the system export: name and source of the specification, where it is
 * named, its providers with the endpoint of each operation, its users and the deviations of the code.
 */
final class ApiContractJson {

    private ApiContractJson() {
    }

    /**
     * Writes a contract.
     *
     * @param contract the contract
     * @return the entry of the export
     */
    static Map<String, Object> write(final ApiContract contract) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", contract.name());
        entry.put("source", contract.specification().source());
        if (!contract.specification().base().isEmpty()) {
            entry.put("base", contract.specification().base());
        }
        if (!contract.specification().version().isEmpty()) {
            entry.put("version", contract.specification().version());
        }
        entry.put("operations", contract.specification().operations().stream().map(operation -> {
            final Map<String, Object> written = new LinkedHashMap<>();
            if (operation.operationId() != null) {
                written.put("operationId", operation.operationId());
            }
            written.put("method", operation.verb());
            written.put("path", operation.path());
            return written;
        }).toList());
        entry.put("origins", contract.origins().stream().map(ApiContractJson::origin).toList());
        entry.put("providers", contract.providers().stream().map(ApiContractJson::provider).toList());
        entry.put("users", contract.users().stream().map(ApiContractJson::user).toList());
        if (!contract.deviations().isEmpty()) {
            entry.put("deviations", contract.deviations().stream().map(ApiContractJson::deviation).toList());
        }
        return entry;
    }

    /**
     * Reads a contract back; unknown or missing fields are left out.
     *
     * @param node the entry of the export
     * @return the contract
     */
    static ApiContract read(final JsonNode node) {
        final String name = node.path("name").asText("");
        final List<ApiOperation> operations = new ArrayList<>();
        for (final JsonNode operation : node.path("operations")) {
            operations.add(new ApiOperation(name, operation.path("operationId").asText(null),
                operation.path("method").asText("GET"), operation.path("path").asText("/")));
        }
        final List<ContractProvider> providers = new ArrayList<>();
        for (final JsonNode provider : node.path("providers")) {
            final String application = provider.path("application").asText("");
            final List<OperationEndpoint> own = new ArrayList<>();
            for (final JsonNode operation : provider.path("operations")) {
                final ApiOperation read = new ApiOperation(name, operation.path("operationId").asText(null),
                    operation.path("method").asText("GET"), operation.path("path").asText("/"));
                if (!operations.contains(read)) {
                    operations.add(read);
                }
                own.add(new OperationEndpoint(read, endpoint(application, operation), stage(operation.path("stage")
                    .asText(""))));
            }
            providers.add(new ContractProvider(application, provider.path("declared").asBoolean(),
                provider.path("analysed").asBoolean(true), own));
        }
        final List<ContractUser> users = new ArrayList<>();
        for (final JsonNode user : node.path("users")) {
            final List<String> ids = new ArrayList<>();
            user.path("operations").forEach(id -> ids.add(id.asText()));
            users.add(new ContractUser(user.path("participant").asText(""), via(user.path("via")),
                user.path("declared").asBoolean(), operations.stream().filter(operation -> ids.contains(
                    operation.id())).toList()));
        }
        final List<ContractOrigin> origins = new ArrayList<>();
        for (final JsonNode origin : node.path("origins")) {
            switch (origin.path("type").asText("")) {
                case "workspace" -> origins.add(new ContractOrigin.Workspace(origin.path("application").asText("")));
                case "consumed" -> origins.add(new ContractOrigin.Consumed(origin.path("application").asText("")));
                case "catalog" -> origins.add(new ContractOrigin.Catalog(origin.path("entity").asText(""),
                    origin.path("file").asText("")));
                case "frontend" -> origins.add(new ContractOrigin.Frontend(origin.path("frontend").asText("")));
                default -> {
                    // an origin of a later version
                }
            }
        }
        final List<ContractDeviation> deviations = new ArrayList<>();
        for (final JsonNode deviation : node.path("deviations")) {
            Arrays.stream(DeviationKind.values()).filter(kind -> kind.label().equals(deviation.path("kind")
                .asText())).findFirst().ifPresent(kind -> deviations.add(new ContractDeviation(kind,
                    deviation.path("application").asText(""), deviation.path("subject").asText(""))));
        }
        return new ApiContract(new ApiSpecification(name, node.path("source").asText(name), operations, null, null,
            null, node.path("base").asText(""), node.path("version").asText("")), origins, providers, users,
            deviations);
    }

    private static ApiEndpoint endpoint(final String application, final JsonNode operation) {
        final String endpoint = operation.path("endpoint").asText("");
        final String path = operation.path("endpointPath").asText("");
        final int hash = endpoint.indexOf('#');
        final int space = path.indexOf(' ');
        if (hash < 0 || space < 0) {
            return null;
        }
        final String type = endpoint.substring(0, hash);
        return new ApiEndpoint(application, path.substring(0, space), path.substring(space + 1), type,
            endpoint.substring(hash + 1), type);
    }

    private static MatchStage stage(final String label) {
        return Arrays.stream(MatchStage.values()).filter(stage -> stage.label().equals(label)).findFirst()
            .orElse(null);
    }

    private static UseVia via(final JsonNode via) {
        return switch (via.path("type").asText("")) {
            case "client" -> new UseVia.Client(TypeRef.of(via.path("client").asText("?")));
            case "processStep" -> new UseVia.ProcessStep(via.path("process").asText(""), via.path("element")
                .asText(""), via.path("client").asText(""));
            case "frontend" -> new UseVia.FrontendCall(via.path("frontend").asText(""));
            default -> new UseVia.Declaration();
        };
    }

    private static Map<String, Object> origin(final ContractOrigin origin) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("type", origin.type());
        switch (origin) {
            case ContractOrigin.Workspace workspace -> entry.put("application", workspace.application());
            case ContractOrigin.Consumed consumed -> entry.put("application", consumed.application());
            case ContractOrigin.Catalog catalog -> {
                entry.put("entity", catalog.entity());
                entry.put("file", catalog.file());
            }
            case ContractOrigin.Frontend frontend -> entry.put("frontend", frontend.frontend());
        }
        return entry;
    }

    private static Map<String, Object> provider(final ContractProvider provider) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("application", provider.application());
        entry.put("declared", provider.declared());
        entry.put("analysed", provider.analysed());
        entry.put("operations", provider.operations().stream().map(ApiContractJson::operation).toList());
        return entry;
    }

    private static Map<String, Object> operation(final OperationEndpoint operation) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        if (operation.operation().operationId() != null) {
            entry.put("operationId", operation.operation().operationId());
        }
        entry.put("method", operation.operation().verb());
        entry.put("path", operation.operation().path());
        if (operation.found()) {
            entry.put("endpoint", operation.endpoint().type() + "#" + operation.endpoint().method());
            entry.put("endpointPath", operation.endpoint().verb() + " " + operation.endpoint().path());
        }
        if (operation.stage() != null) {
            entry.put("stage", operation.stage().label());
        }
        if (operation.ambiguous()) {
            entry.put("ambiguous", true);
        }
        return entry;
    }

    private static Map<String, Object> user(final ContractUser user) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("participant", user.participant());
        entry.put("declared", user.declared());
        final Map<String, Object> via = new LinkedHashMap<>();
        via.put("type", user.via().type());
        switch (user.via()) {
            case UseVia.Client client -> via.put("client", client.client().qualifiedName());
            case UseVia.ProcessStep step -> {
                via.put("process", step.process());
                via.put("element", step.element());
                via.put("client", step.client());
            }
            case UseVia.FrontendCall call -> via.put("frontend", call.frontend());
            case UseVia.Declaration declaration -> {
                // only the declaration in the workspace
            }
        }
        entry.put("via", via);
        entry.put("operations", user.operations().stream().map(ApiOperation::id).toList());
        return entry;
    }

    private static Map<String, Object> deviation(final ContractDeviation deviation) {
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("kind", deviation.kind().label());
        if (!deviation.application().isEmpty()) {
            entry.put("application", deviation.application());
        }
        if (!deviation.subject().isEmpty()) {
            entry.put("subject", deviation.subject());
        }
        return entry;
    }
}
