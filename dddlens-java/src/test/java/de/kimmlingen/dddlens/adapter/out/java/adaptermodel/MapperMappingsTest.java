package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("MapperMappings")
class MapperMappingsTest {

    private static final String BASE = "demo.mapping";

    @TempDir
    private Path folder;

    @Test
    @DisplayName("keeps the other mappings of a mapper when a type of one method is missing")
    void shouldSkipMethodWithMissingType() throws IOException {
        // compiled here and not on the class path of the test, so that the class file can be missing
        final Path classes = compile("""
            package demo.mapping;
            public interface OrderMapper {
                Order toOrder(OrderRow row);
                Order fromModel(GeneratedOrderModel model);
            }
            record Order(String id) { }
            record OrderRow(String id) { }
            record GeneratedOrderModel(String id) { }
            """);
        Files.delete(classes.resolve("demo/mapping/GeneratedOrderModel.class"));

        try (CodeTypes code = new CodeTypes(new AnalysisInput(List.of(classes), List.of(), null), BASE)) {
            final MapperMappings mappings = new MapperMappings(new AdapterTypes(code, BASE, null, null),
                new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), BASE, List.of()));

            assertThat(mappings.ownMappings(code.find(BASE + ".OrderMapper").orElseThrow()))
                .extracting(mapping -> mapping.source().getSimpleName() + "->" + mapping.target().getSimpleName())
                .containsExactly("OrderRow->Order");
        }
    }

    private Path compile(final String source) throws IOException {
        final Path file = folder.resolve("src/demo/mapping/OrderMapper.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, source);
        final Path classes = folder.resolve("classes");
        Files.createDirectories(classes);
        final int code = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.toString(),
            file.toString());
        assertThat(code).isZero();
        return classes;
    }
}
