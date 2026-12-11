package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.databind.ObjectMapper;
import de.kimmlingen.dddlens.application.rolemodel.model.BasisKind;
import de.kimmlingen.dddlens.application.rolemodel.model.InputBasis;
import de.kimmlingen.dddlens.application.rolemodel.model.LombokUse;
import de.kimmlingen.dddlens.application.rolemodel.model.RepositoryOrigin;
import de.kimmlingen.dddlens.application.rolemodel.model.SkippedFile;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Basis in the exports")
class BasisExportTest {

    private static final String HASH = "500158f732419217507c7656904b8e6aa1bcc0d6";

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    @DisplayName("is left out for classes from the repository and the running build")
    void shouldLeaveOutEarlierWays() {
        assertThat(BasisExport.of(InputBasis.REPOSITORY)).isNull();
        assertThat(BasisExport.of(InputBasis.BUILD)).isNull();
        assertThat(BasisExport.of(null)).isNull();
    }

    @Test
    @DisplayName("names kind and reason for the classes of a project, without lists")
    void shouldDescribeClassesOfProject() throws Exception {
        final String json = mapper.writeValueAsString(BasisExport.of(new InputBasis(BasisKind.CLASSES_PROJECT,
            "every analysed module has compiled classes", null, null)));

        assertThat(json).isEqualTo("{\"kind\":\"classes-project\",\"reason\":\"every analysed module has compiled"
            + " classes\"}");
    }

    @Test
    @DisplayName("lists files, missing types, methods, dependencies, Lombok and the repository for sources")
    void shouldDescribeSources() throws Exception {
        final SourceReport report = new SourceReport(30, List.of(new SkippedFile("shop/a.kt",
            SkippedFile.Reason.OTHER_LANGUAGE)), new TreeMap<>(Map.<String, SortedSet<String>>of("OrdersApi",
            new TreeSet<>(Set.of("demo.web.OrderController")))), new TreeSet<>(Set.of("demo.web.OrderController#get")),
            List.of("g:missing:1"), new LombokUse(LombokUse.Mode.AGENT, "1.18.48"));
        final InputBasis basis = new InputBasis(BasisKind.SOURCES, "sources requested", report,
            new RepositoryOrigin("https://github.com/acme/shop", HASH, HASH));

        final String json = mapper.writeValueAsString(BasisExport.of(basis));

        assertThat(json).isEqualTo("{\"kind\":\"sources\",\"reason\":\"sources requested\",\"filesRead\":30,"
            + "\"skippedFiles\":[{\"path\":\"shop/a.kt\",\"reason\":\"other-language\"}],"
            + "\"missingTypes\":{\"OrdersApi\":[\"demo.web.OrderController\"]},"
            + "\"uncompilableMethods\":[\"demo.web.OrderController#get\"],"
            + "\"unresolvedDependencies\":[\"g:missing:1\"],\"lombok\":{\"mode\":\"agent\",\"version\":\"1.18.48\"},"
            + "\"repository\":{\"url\":\"https://github.com/acme/shop\",\"requested\":\"" + HASH + "\",\"commit\":\""
            + HASH + "\"}}");
    }

    @Test
    @DisplayName("names a fetched repository also for classes from the repository, and leaves out absent Lombok")
    void shouldDescribeFetchedRepository() throws Exception {
        final String withRepository = mapper.writeValueAsString(BasisExport.of(new InputBasis(
            BasisKind.CLASSES_REPOSITORY, null, null, new RepositoryOrigin("https://host/a/b", "tags/v1", HASH))));
        final String withoutLombok = mapper.writeValueAsString(BasisExport.of(new InputBasis(BasisKind.SOURCES,
            "x", new SourceReport(1, null, null, null, null, null), null)));

        assertThat(withRepository).startsWith("{\"kind\":\"classes-repository\",\"repository\":");
        assertThat(withoutLombok).doesNotContain("lombok");
    }
}
