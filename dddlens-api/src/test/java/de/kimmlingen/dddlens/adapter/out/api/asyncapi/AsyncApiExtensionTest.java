package de.kimmlingen.dddlens.adapter.out.api.asyncapi;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.adapter.out.api.ApiTextAdapter;
import de.kimmlingen.dddlens.application.frontend.port.out.ApiDescriptionPort.References;
import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.api.ContractChannel;
import de.kimmlingen.dddlens.domain.api.ContractMessage;
import de.kimmlingen.dddlens.domain.api.MessageOperation;
import de.kimmlingen.dddlens.domain.api.MessageOperation.Direction;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.spi.ExtensionKind;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AsyncApiExtensionTest {

    private final AsyncApiExtension extension = new AsyncApiExtension();
    private final ApiTextAdapter texts = new ApiTextAdapter();

    @TempDir
    private Path temp;

    @Test
    @DisplayName("reads channels, address templates, operations and messages of a bundled 3.0 description")
    void shouldReadBundledVersion3() throws Exception {
        final ApiSpecification specification = read("bundled-3.0.yaml");

        assertThat(specification.name()).isEqualTo("Shop events");
        assertThat(specification.channels()).extracting(ContractChannel::name)
            .containsExactly("invoices", "orderEvents");
        final ContractChannel orders = specification.channel("orderEvents").orElseThrow();
        assertThat(orders.address().text()).isEqualTo("shop.{region}.orders-{stage}.{major}");
        assertThat(orders.address().parameters()).containsExactly("region", "stage", "major");
        assertThat(orders.hasAddress("shop.eu.orders-test.1")).isTrue();
        assertThat(orders.title()).isEqualTo("Order events");
        assertThat(orders.description()).isEqualTo("Orders placed and cancelled in the shop.");
        assertThat(orders.messages()).containsExactly(
            new ContractMessage("OrderPlaced", "An order was placed", "OrderPlaced", "EventHeader"),
            new ContractMessage("OrderCancelled", "An order was cancelled", "OrderCancelled", "EventHeader"));
        assertThat(specification.channel("invoices").orElseThrow().messages())
            .containsExactly(new ContractMessage("InvoiceIssued", null, "Invoice", null));
        assertThat(specification.messageOperations()).containsExactly(
            new MessageOperation("publishOrderEvent", Direction.SEND, "orderEvents",
                List.of("OrderPlaced", "OrderCancelled")),
            new MessageOperation("receiveInvoice", Direction.RECEIVE, "invoices", List.of()));
        assertThat(specification.findings()).isEmpty();
    }

    @Test
    @DisplayName("reads a description split over files like the bundled one")
    void shouldReadSplitLikeBundled() throws Exception {
        final ApiSpecification bundled = read("bundled-3.0.yaml");
        final ApiSpecification split = read("split/asyncapi.yaml");

        assertThat(split.channels()).isEqualTo(bundled.channels());
        assertThat(split.messageOperations()).isEqualTo(bundled.messageOperations());
        assertThat(split.findings()).isEmpty();
    }

    @Test
    @DisplayName("follows references between entries of a jar")
    void shouldFollowReferencesInsideAJar() throws Exception {
        final Path jar = temp.resolve("events.jar");
        final Path split = resource("split/asyncapi.yaml").getParent();
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(zip, "META-INF/asyncapi.yaml", split.resolve("asyncapi.yaml"));
            for (final String file : List.of("messages/OrderPlaced.yaml", "messages/OrderCancelled.yaml",
                "schemas/EventHeader.yaml", "schemas/OrderPlaced.yaml", "schemas/OrderCancelled.yaml")) {
                put(zip, "META-INF/" + file, split.resolve(file));
            }
        }
        final List<String> descriptions = texts.descriptions(jar);
        assertThat(descriptions).singleElement().asString().startsWith("jar:file:")
            .endsWith("!/META-INF/asyncapi.yaml");
        final String location = descriptions.getFirst();

        final ApiSpecification specification = extension.read("events", "events.jar",
            texts.location(location).orElseThrow(), references(location)).orElseThrow();

        assertThat(specification.channels()).isEqualTo(read("bundled-3.0.yaml").channels());
        assertThat(specification.findings()).isEmpty();
    }

    @Test
    @DisplayName("maps 2.6 onto the same model with the direction turned round")
    void shouldMapVersion26() throws Exception {
        final ApiSpecification specification = read("v2.6.yaml");

        assertThat(specification.channels()).extracting(ContractChannel::name)
            .containsExactly("billing.invoices", "shop.orders");
        final ContractChannel orders = specification.channel("shop.orders").orElseThrow();
        assertThat(orders.address().text()).isEqualTo("shop.orders");
        assertThat(orders.messages()).containsExactly(
            new ContractMessage("OrderPlaced", "An order was placed", "OrderPlaced", null),
            new ContractMessage("OrderCancelled", null, "OrderCancelled", null));
        assertThat(specification.messageOperations()).containsExactlyInAnyOrder(
            new MessageOperation("publishOrderEvent", Direction.SEND, "shop.orders",
                List.of("OrderPlaced", "OrderCancelled")),
            new MessageOperation("receiveInvoice", Direction.RECEIVE, "billing.invoices", List.of("InvoiceIssued")));
    }

    @Test
    @DisplayName("reads 2.0 as JSON and names operations without identifier by verb and channel")
    void shouldReadVersion20Json() throws Exception {
        final ApiSpecification specification = read("v2.0.json");

        assertThat(specification.name()).isEqualTo("Billing events");
        assertThat(specification.messageOperations()).containsExactly(new MessageOperation(
            "subscribe billing.invoices", Direction.SEND, "billing.invoices", List.of("InvoiceIssued")));
        assertThat(specification.channel("billing.invoices").orElseThrow().messages())
            .containsExactly(new ContractMessage("InvoiceIssued", null, "Invoice", null));
    }

    @Test
    @DisplayName("reports version 1 as not supported and reads no channels")
    void shouldRejectVersion1() throws Exception {
        final ApiSpecification specification = read("v1.2.yaml");

        assertThat(specification.channels()).isEmpty();
        assertThat(specification.findings()).extracting(Finding::category)
            .containsExactly(FindingCategory.ASYNCAPI_VERSION_UNSUPPORTED);
        assertThat(specification.findings().getFirst().arguments()).containsExactly("v1.2.yaml", "1.2.0");
    }

    @Test
    @DisplayName("reports circles, missing files and missing parts and leaves out what they name")
    void shouldReportUnresolvedReferences() throws Exception {
        final ApiSpecification specification = read("broken.yaml");

        assertThat(specification.channels()).extracting(ContractChannel::name).containsExactly("orders");
        assertThat(specification.channel("orders").orElseThrow().messages()).isEmpty();
        assertThat(specification.findings()).extracting(Finding::category).containsOnly(
            FindingCategory.REFERENCE_UNRESOLVED);
        assertThat(specification.findings()).extracting(finding -> finding.arguments().get(2))
            .contains("it leads in a circle", "the document cannot be read", "the document has no such part");
    }

    @Test
    @DisplayName("knows only AsyncAPI and describes itself as description of interfaces")
    void shouldKnowOnlyAsyncApi() {
        assertThat(extension.read("x", "x", "openapi: 3.0.0\npaths: {}\n")).isEmpty();
        assertThat(extension.read("x", "x", "- not: an object")).isEmpty();
        assertThat(extension.read("x", "x", "{")).isEmpty();
        assertThat(extension.describe().kind()).isEqualTo(ExtensionKind.API_DESCRIPTION);
        assertThat(extension.describe().id()).isEqualTo(AsyncApiExtension.ID);
    }

    @Test
    @DisplayName("stays inside the description without a reader of references")
    void shouldStayInsideWithoutReferences() throws Exception {
        final ApiSpecification specification = extension.read("events", "split",
            Files.readString(resource("split/asyncapi.yaml"), StandardCharsets.UTF_8)).orElseThrow();

        assertThat(specification.channel("orderEvents").orElseThrow().messages()).isEmpty();
        assertThat(specification.findings()).isNotEmpty();
    }

    private ApiSpecification read(final String fixture) throws Exception {
        final Path file = resource(fixture);
        final String location = file.toUri().toString();
        return extension.read("events", file.getFileName().toString(), Files.readString(file,
            StandardCharsets.UTF_8), references(location)).orElseThrow();
    }

    private References references(final String location) {
        return new References() {

            @Override
            public String location() {
                return location;
            }

            @Override
            public Optional<String> read(final String other) {
                return texts.location(other);
            }
        };
    }

    private static Path resource(final String fixture) throws URISyntaxException {
        return Path.of(AsyncApiExtensionTest.class.getResource("/asyncapi/" + fixture).toURI());
    }

    private static void put(final ZipOutputStream zip, final String name, final Path file) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        final OutputStream out = zip;
        out.write(Files.readAllBytes(file));
        zip.closeEntry();
    }
}
