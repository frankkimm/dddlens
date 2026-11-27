package de.kimmlingen.dddlens.adapter.in.web;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("UiServer")
class UiServerTest {

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    private static UiUseCases useCases() {
        final de.kimmlingen.dddlens.bootstrap.DddlensRunner runner = new de.kimmlingen.dddlens.bootstrap.DddlensRunner();
        return new UiUseCases(runner.loadView(), runner.openWorkspace(), runner.readSourceFile(),
            runner.loadFixOptions(), runner.previewCorrection(), runner.correctAssignment(), runner.quickRun(),
            runner.loadAnalysis(), runner.startAnalysis(),
            runner.loadConfiguration(), runner.previewRuleChange(), runner.changeRules(),
            runner.runWorkspace(), runner.recordState(), runner.loadSettings(), runner.changeSettings(),
            runner.loadPendingChanges(), runner.discardChanges(), runner.commitChanges(), runner.loadHistory(),
            runner.loadComparison(), runner.loadCodeChanges(), runner.loadCodeDiff(), runner.inspectSources(), runner.testBuildCommand(), runner.saveWorkspace(), runner.generateConfiguration(),
            runner.loadAccessOptions(), runner.previewAccess(), runner.setAccess());
    }

    @Test
    @DisplayName("serves the page of the browser application or the placeholder on the loopback address")
    void shouldServeThePage() throws Exception {
        try (UiServer server = new UiServer("127.0.0.1", 0, useCases())) {
            final int port = server.start();

            final HttpResponse<String> page = http.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + "/")).build(), HttpResponse.BodyHandlers.ofString());

            assertThat(page.statusCode()).isEqualTo(200);
            assertThat(page.body()).contains("<title>dddlens");
        }
    }

    @Test
    @DisplayName("streams events to the browser")
    void shouldStreamEvents() throws Exception {
        try (UiServer server = new UiServer("127.0.0.1", 0, useCases())) {
            final int port = server.start();

            final HttpResponse<java.io.InputStream> stream = http.send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + "/api/events")).header("Accept", "text/event-stream").build(),
                HttpResponse.BodyHandlers.ofInputStream());
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream.body(),
                StandardCharsets.UTF_8))) {
                assertThat(stream.headers().firstValue("content-type")).hasValueSatisfying(
                    type -> assertThat(type).startsWith("text/event-stream"));
                assertThat(reader.readLine()).isEqualTo("event: hello");
                server.publish("run.stage", "{\"stage\":\"BUILD\"}");
                String line = reader.readLine();
                while (line != null && !line.startsWith("event: run.stage")) {
                    line = reader.readLine();
                }
                assertThat(line).isEqualTo("event: run.stage");
                assertThat(reader.readLine()).isEqualTo("data: {\"stage\":\"BUILD\"}");
            }
        }
    }
}
