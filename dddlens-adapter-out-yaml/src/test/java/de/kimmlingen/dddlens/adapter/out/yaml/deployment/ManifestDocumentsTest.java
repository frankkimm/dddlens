package de.kimmlingen.dddlens.adapter.out.yaml.deployment;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Documents of rendered manifests")
class ManifestDocumentsTest {

    @Test
    @DisplayName("splits the documents, keeps the template and leaves out empty and broken ones")
    void shouldSplitDocuments() {
        final String text = """
            ---
            # Source: order/templates/service.yaml
            apiVersion: v1
            kind: Service
            metadata:
              name: order
            ---
            # Source: order/templates/empty.yaml
            ---
            kind: [broken
            --- # comment after the separator
            apiVersion: apps/v1
            kind: Deployment
            metadata:
              name: order
            """;

        assertThat(new ManifestDocuments().read(text)).satisfiesExactly(
            service -> {
                assertThat(service.template()).isEqualTo("templates/service.yaml");
                assertThat(service.content()).containsEntry("kind", "Service")
                    .containsEntry("metadata", Map.of("name", "order"));
            },
            deployment -> {
                assertThat(deployment.template()).isNull();
                assertThat(deployment.content()).containsEntry("kind", "Deployment");
            });
        assertThat(new ManifestDocuments().read(null)).isEmpty();
    }

    @Test
    @DisplayName("masks the values of a secret and keeps the rest of a document")
    void shouldMaskTheValuesOfSecrets() {
        final ManifestDocuments documents = new ManifestDocuments();
        final String text = """
            apiVersion: v1
            kind: Secret
            metadata:
              name: db
            data:
              password: c2VjcmV0
            stringData:
              user: order
            ---
            apiVersion: v1
            kind: ConfigMap
            metadata:
              name: config
            data:
              url: http://payment
            """;

        final List<ManifestDocuments.Document> read = documents.read(text);

        assertThat(documents.masked(read.get(0))).contains("kind: Secret", "password: " + ManifestDocuments.MASK,
            "user: " + ManifestDocuments.MASK).doesNotContain("c2VjcmV0", "order");
        assertThat(documents.masked(read.get(1))).contains("kind: ConfigMap", "url: http://payment")
            .doesNotStartWith("---");
    }
}
