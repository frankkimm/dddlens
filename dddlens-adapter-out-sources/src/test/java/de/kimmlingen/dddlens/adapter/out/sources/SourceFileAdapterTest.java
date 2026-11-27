package de.kimmlingen.dddlens.adapter.out.sources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SourceFileAdapter")
class SourceFileAdapterTest {

    @TempDir
    private Path project;

    @Test
    @DisplayName("finds the file of a type and of a nested type in the source folders of the modules")
    void shouldFindTheSourceFile() throws IOException {
        final Path order = write("shop-domain/src/main/java/com/example/shop/Order.java");
        write("target/src/main/java/com/example/shop/Stale.java");
        final Path service = write("shop-app/src/main/java/com/example/shop/app/PlaceOrderService.java");
        final SourceFileAdapter adapter = new SourceFileAdapter();

        assertThat(adapter.locate(project, "com.example.shop.Order")).contains(order);
        assertThat(adapter.locate(project, "com.example.shop.Order$Line")).contains(order);
        assertThat(adapter.locate(project, "com.example.shop.Order.Line")).contains(order);
        assertThat(adapter.locate(project, "com.example.shop.app.PlaceOrderService")).contains(service);
        assertThat(adapter.locate(project, "com.example.shop.Stale")).isEmpty();
        assertThat(adapter.locate(project.resolve("missing"), "com.example.shop.Order")).isEmpty();
    }

    private Path write(final String relative) throws IOException {
        final Path file = project.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, "class X {}");
    }
}
