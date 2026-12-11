package de.kimmlingen.dddlens.adapter.out.typescript;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TypeScriptParser")
class TypeScriptParserTest {

    private static TypeScriptParser parser;

    @BeforeAll
    static void start() {
        parser = new TypeScriptParser();
    }

    @AfterAll
    static void stop() {
        parser.close();
    }

    @Test
    @DisplayName("condenses classes with decorators, injections, methods and their calls into facts")
    void shouldCondenseClasses() {
        final Map<String, String> files = new LinkedHashMap<>();
        files.put("src/app/api.service.ts", """
            import { Injectable, inject } from '@angular/core';
            import { HttpClient } from '@angular/common/http';
            import { environment } from '../environments/environment';
            const enc = encodeURIComponent;
            @Injectable({ providedIn: 'root' })
            export class ApiService {
              private readonly http = inject(HttpClient);
              private readonly base = `${environment.api}/orders`;
              order(id: string) {
                return this.http.get(`${this.base}/${enc(id)}`);
              }
            }
            """);
        final List<JsonNode> facts = parser.parse(files);

        final JsonNode service = facts.getFirst().path("classes").get(0);
        assertThat(service.path("name").asText()).isEqualTo("ApiService");
        assertThat(service.path("decorators").get(0).path("n").asText()).isEqualTo("Injectable");
        assertThat(facts.getFirst().path("imports").get(2).path("from").asText()).isEqualTo(
            "../environments/environment");
        final JsonNode order = member(service, "order");
        final JsonNode call = order.path("c").get(0);
        assertThat(call.path("f").path("n").asText()).isEqualTo("get");
        assertThat(call.path("a").get(0).path("k").asText()).isEqualTo("t");
        assertThat(call.path("line").asInt()).isEqualTo(10);
        assertThat(member(service, "http").path("init").path("f").path("v").asText()).isEqualTo("inject");
    }

    @Test
    @DisplayName("resolves an address from a static constant of the class")
    void shouldResolveAStaticConstant() {
        final Map<String, String> files = new LinkedHashMap<>();
        files.put("src/app/bff.service.ts", """
            import { Injectable, inject } from '@angular/core';
            import { HttpClient } from '@angular/common/http';
            @Injectable({ providedIn: 'root' })
            export class BffService {
              static readonly BASE = '/api/bff';
              private readonly http = inject(HttpClient);
              items(id: string) {
                return this.http.get(`${BffService.BASE}/items/${encodeURIComponent(id)}`);
              }
            }
            """);
        final ProjectFacts facts = new ProjectFacts(parser.parse(files));
        final ProjectFacts.ClassFacts service = facts.classes().get("BffService");
        final JsonNode url = member(service.facts(), "items").path("c").get(0).path("a").get(0);

        assertThat(facts.evaluate(url, new ProjectFacts.Scope(service.file(), service, Map.of())))
            .isEqualTo("/api/bff/items/" + ProjectFacts.PLACEHOLDER);
    }

    @Test
    @DisplayName("evaluates a property of the environment where it is declared, with the constants of its file")
    void shouldResolveTheEnvironmentInItsFile() {
        final Map<String, String> files = new LinkedHashMap<>();
        files.put("src/environments/environment.ts", """
            const coreUrl = '/api/core';
            export const environment = { units: `${coreUrl}/units` };
            """);
        files.put("src/app/units.service.ts", """
            import { HttpClient } from '@angular/common/http';
            import { inject } from '@angular/core';
            import { environment } from '../environments/environment';
            export class UnitsService {
              private readonly http = inject(HttpClient);
              private readonly base = environment.units;
              unit(id: string) {
                return this.http.get(`${this.base}/${id}`);
              }
            }
            """);
        final ProjectFacts facts = new ProjectFacts(parser.parse(files));
        final ProjectFacts.ClassFacts service = facts.classes().get("UnitsService");
        final JsonNode url = member(service.facts(), "unit").path("c").get(0).path("a").get(0);

        assertThat(facts.evaluate(url, new ProjectFacts.Scope(service.file(), service, Map.of())))
            .isEqualTo("/api/core/units/" + ProjectFacts.PLACEHOLDER);
    }

    @Test
    @DisplayName("resolves an address from a helper method of the class with its arguments")
    void shouldResolveAHelperMethod() {
        final Map<String, String> files = new LinkedHashMap<>();
        files.put("src/app/sets.service.ts", """
            import { HttpClient } from '@angular/common/http';
            import { inject } from '@angular/core';
            export class SetsService {
              private readonly http = inject(HttpClient);
              versions(unit: string) {
                return this.http.get(`${this.setBase(unit)}/versions`);
              }
              private setBase(unit: string): string {
                return `/api/core/units/${unit}/sets`;
              }
            }
            """);
        final ProjectFacts facts = new ProjectFacts(parser.parse(files));
        final ProjectFacts.ClassFacts service = facts.classes().get("SetsService");
        final JsonNode url = member(service.facts(), "versions").path("c").get(0).path("a").get(0);

        assertThat(facts.evaluate(url, new ProjectFacts.Scope(service.file(), service, Map.of())))
            .isEqualTo("/api/core/units/" + ProjectFacts.PLACEHOLDER + "/sets/versions");
    }

    @Test
    @DisplayName("reads routes, lazy imports and a broken file without stopping")
    void shouldReadRoutesAndBrokenFiles() {
        final Map<String, String> files = new LinkedHashMap<>();
        files.put("src/app/app.routes.ts", """
            export const routes: Routes = [
              { path: '', redirectTo: 'orders', pathMatch: 'full' },
              { path: 'orders', loadComponent: () => import('./orders').then(m => m.OrdersPage) },
            ];
            """);
        files.put("src/app/broken.ts", "export class { ");

        final List<JsonNode> facts = parser.parse(files);

        final JsonNode routes = facts.getFirst().path("consts").get(0);
        assertThat(routes.path("type").asText()).isEqualTo("Routes");
        final JsonNode lazy = routes.path("e").path("i").get(1).path("p").path("loadComponent");
        assertThat(lazy.path("r").path("f").path("o").path("k").asText()).isEqualTo("import");
        assertThat(facts.get(1).path("file").asText()).isEqualTo("src/app/broken.ts");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"Java.type('java.lang.System').exit(1)", "Polyglot.eval('js', '1')",
        "require('fs').readFileSync('/etc/passwd')", "new java.io.File('x').exists()",
        "load('https://example.com/x.js')", "process.env.PATH"})
    @DisplayName("the JavaScript reaches nothing beyond the strings it gets")
    void shouldShutOffTheHost(final String attempt) {
        try (Context context = TypeScriptParser.sandbox()) {
            assertThatThrownBy(() -> context.eval("js", attempt)).isInstanceOf(PolyglotException.class);
        }
    }

    private static JsonNode member(final JsonNode type, final String name) {
        for (final JsonNode member : type.path("members")) {
            if (name.equals(member.path("name").asText())) {
                return member;
            }
        }
        throw new AssertionError("no member " + name);
    }
}
