package de.kimmlingen.dddlens.acceptance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.adapter.out.maven.MimaArtifactResolutionAdapter;
import de.kimmlingen.dddlens.bootstrap.DddlensRequest;
import de.kimmlingen.dddlens.bootstrap.DddlensRunner;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Diagrams of adapters outside the scope at the interfaces and ports they implement")
class AdapterDiagramPlacesAcceptanceTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The export names only diagrams with an image written; PlantUML renders them in the process. */
    private static final String IMAGES = """

        output:
          formats: [plantuml, svg]
          svg:
            sources: [plantuml]
            isolation: in-process
        """;

    @Test
    @DisplayName("names the offered interface of a controller and the ports of a group and of an adapter without group")
    void shouldNameWhatTheAdaptersImplement() throws IOException {
        final JsonNode model = run("order-adapters", text("order-adapters"), "adapter-places");

        assertThat(implemented(model, "ADAPTER_IN_DETAIL", "com.example.shop.adapter.in.rest.OrdersController"))
            .containsExactly("com.example.shop.api.rest.OrdersApi");
        assertThat(implemented(model, "ADAPTER_OUT_DETAIL",
            "com.example.shop.adapter.out.persistence.OrderPersistenceAdapter")).containsExactly(
                "com.example.shop.application.port.out.OrderQueryPort",
                "com.example.shop.application.port.out.OrderRepository");
        assertThat(implemented(model, "ADAPTER_OUT_DETAIL", "com.example.shop.adapter.out.payment.PaymentClientAdapter"))
            .containsExactly("com.example.shop.application.port.out.PaymentPort");
        for (final JsonNode diagram : model.path("diagrams")) {
            if (!diagram.path("kind").asText().startsWith("ADAPTER_")) {
                assertThat(diagram.has("implements")).as(diagram.path("id").asText()).isFalse();
            }
        }
    }

    @Test
    @DisplayName("leaves the implemented interfaces empty for a controller without one, which calls its use case")
    void shouldLeaveAControllerWithoutInterfaceToItsUseCase() throws IOException {
        final String text = text("billing-spring").replace("adapters:\n", "adapters:\n  in:\n    package: web..\n")
            + "\ndiagrams:\n  adapters: true\n";
        final JsonNode model = run("billing-spring", text, "adapter-places-billing");
        final String controller = "com.example.billing.web.PaymentController";

        assertThat(implemented(model, "ADAPTER_IN_DETAIL", controller)).isEmpty();
        final List<String> callers = new ArrayList<>();
        for (final JsonNode useCase : model.path("useCases")) {
            for (final JsonNode participant : useCase.path("participants")) {
                if ("CALLER".equals(participant.path("reach").asText())) {
                    callers.add(participant.path("type").asText());
                }
            }
        }
        assertThat(callers).contains(controller);
    }

    private static String text(final String example) throws IOException {
        return Files.readString(Examples.classes(example).getParent().getParent().resolve("dddlens.yaml"),
            StandardCharsets.UTF_8);
    }

    private static JsonNode run(final String example, final String text, final String name) throws IOException {
        final Path config = Examples.output(name).getParent().resolve(name + ".yaml");
        Files.createDirectories(config.getParent());
        // the section output of the example gives way to the one with images; a key may be given only once
        Files.writeString(config, text.replaceAll("(?m)^output:\\R(?:[ \\t].*\\R?)*", "") + IMAGES,
            StandardCharsets.UTF_8);
        new DddlensRunner(new MimaArtifactResolutionAdapter(), new ClasspathRenderers(Set.of())).run(
            new DddlensRequest(config, List.of(Examples.classes(example)), Examples.classpath(), Examples.output(name),
                false));
        return JSON.readTree(Examples.output(name).resolve("model.json").toFile());
    }

    /** The implemented interfaces of the diagram of a kind that shows the adapter; fails without such a diagram. */
    private static List<String> implemented(final JsonNode model, final String kind, final String adapter) {
        for (final JsonNode diagram : model.path("diagrams")) {
            final List<String> shown = new ArrayList<>();
            shown.add(diagram.path("subject").asText());
            diagram.path("types").forEach(type -> shown.add(type.asText()));
            if (kind.equals(diagram.path("kind").asText()) && shown.contains(adapter)) {
                final List<String> implemented = new ArrayList<>();
                diagram.path("implements").forEach(type -> implemented.add(type.asText()));
                return implemented;
            }
        }
        throw new AssertionError("no diagram " + kind + " of " + adapter + " in " + model.path("diagrams"));
    }
}
