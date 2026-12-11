package de.kimmlingen.dddlens.testsupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ModelComparison")
class ModelComparisonTest {

    private static final String BEFORE = """
        {"formatVersion": 1, "generator": {"dddlens": "0.1.0"},
         "types": [{"name": "a.Order", "roles": [{"role": "AGGREGATE_ROOT",
           "source": {"kind": "YAML_CLASS", "ref": "a.Order"}, "overruled": []}],
           "partition": {"name": "Orders", "basis": "CLASS"}}]}
        """;

    @TempDir
    private Path folder;

    @Test
    @DisplayName("takes two exports with another origin of their facts as the same model")
    void shouldIgnoreTheOriginOfFacts() throws IOException {
        final String after = BEFORE.replace("\"kind\": \"YAML_CLASS\", \"ref\": \"a.Order\"",
            "\"kind\": \"CONVENTION\", \"ref\": \"partitionPackages\"").replace("\"CLASS\"", "\"PACKAGE\"")
            .replace("0.1.0", "0.2.0");

        assertThat(ModelComparison.differences(write("before.json", BEFORE), write("after.json", after))).isEmpty();
    }

    @Test
    @DisplayName("names a differing role and a differing part with their path")
    void shouldNameDifferences() throws IOException {
        final String after = BEFORE.replace("AGGREGATE_ROOT", "ENTITY").replace("Orders", "Billing");

        assertThat(ModelComparison.differences(write("before.json", BEFORE), write("after.json", after)))
            .containsExactly(".types[a.Order].partition.name: \"Orders\" -> \"Billing\"",
                ".types[a.Order].roles[0].role: \"AGGREGATE_ROOT\" -> \"ENTITY\"");
    }

    private Path write(final String name, final String text) throws IOException {
        return Files.writeString(folder.resolve(name), text, StandardCharsets.UTF_8);
    }
}
