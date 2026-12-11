package de.kimmlingen.dddlens.adapter.out.typescript;

import de.kimmlingen.dddlens.domain.frontend.FrontendApplication;
import de.kimmlingen.dddlens.domain.frontend.Route;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Routes spread from other files")
class RouteSpreadTest {

    @TempDir
    private Path project;

    @Test
    @DisplayName("takes the routes of a constant spread into the routes of the router, from another file")
    void shouldReadSpreadRoutes() throws IOException {
        write("package.json", "{ \"dependencies\": { \"@angular/core\": \"19.0.0\" } }");
        write("angular.json", "{ \"projects\": { \"web\": { \"sourceRoot\": \"src\" } } }");
        // documentation beside the application, outside the source folder of angular.json
        write("docs/playground.component.ts", """
            import { Component } from '@angular/core';
            @Component({ selector: 'doc-playground', template: '' })
            export class PlaygroundComponent {}
            """);
        write("src/app/app.config.ts", """
            import { provideRouter } from '@angular/router';
            import { routes } from './app.routes';
            export const appConfig = { providers: [provideRouter(routes)] };
            """);
        write("src/app/welcome.component.ts", """
            import { Component } from '@angular/core';
            @Component({ selector: 'app-welcome', template: '<p>Welcome</p>' })
            export class WelcomeComponent {}
            """);
        write("src/app/app.routes.ts", """
            import { Routes } from '@angular/router';
            import { ownerRoutes } from './owners/owners.routes';
            import { WelcomeComponent } from './welcome.component';
            export const routes: Routes = [
              ...ownerRoutes,
              { path: 'welcome', component: WelcomeComponent },
            ];
            """);
        write("src/app/owners/owners.routes.ts", """
            import { Routes } from '@angular/router';
            import { OwnerListComponent } from './owner-list.component';
            export const ownerRoutes: Routes = [
              { path: 'owners', component: OwnerListComponent },
              { path: 'owners/:id', component: OwnerListComponent },
            ];
            """);

        final FrontendApplication frontend = new TypeScriptLanguageExtension().read("web", project, List.of())
            .orElseThrow();

        assertThat(frontend.allRoutes()).extracting(Route::path).containsExactly("owners", "owners/:id", "welcome");
        assertThat(frontend.allRoutes()).extracting(Route::component)
            .containsExactly("OwnerListComponent", "OwnerListComponent", "WelcomeComponent");
        assertThat(frontend.components()).extracting(component -> component.name()).contains("WelcomeComponent")
            .doesNotContain("PlaygroundComponent");
    }

    private void write(final String file, final String text) throws IOException {
        final Path target = project.resolve(file);
        Files.createDirectories(target.getParent());
        Files.writeString(target, text, StandardCharsets.UTF_8);
    }
}
