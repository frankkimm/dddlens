package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Lines of templates")
class TemplateLinesTest {

    private static Resource resource(final String kind, final String template) {
        return new Resource(kind, "", kind.toLowerCase(), "shop", null, null, template, null, null);
    }

    @Test
    @DisplayName("finds the line of each resource in the order of rendering and falls back to the first line")
    void shouldLocate() {
        final Map<String, String> templates = Map.of("templates/mesh.yaml", """
            {{- if .Values.mesh }}
            apiVersion: v1
            kind: VirtualService
            ---
            kind: "DestinationRule"
            ---
            kind: VirtualService # second
            """, "templates/odd.yaml", "kind: {{ .Values.kind }}\n");

        final List<Resource> located = TemplateLines.locate(List.of(resource("VirtualService", "templates/mesh.yaml"),
            resource("DestinationRule", "templates/mesh.yaml"), resource("VirtualService", "templates/mesh.yaml"),
            resource("Service", "templates/odd.yaml"), resource("Secret", null),
            resource("Job", "templates/missing.yaml")), path -> Optional.ofNullable(templates.get(path)));

        assertThat(located).extracting(Resource::line).containsExactly(3, 5, 7, 1, 0, 0);
    }
}
