package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.adaptermodel.systemfixture.DatabaseFixtures;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("DatabaseAccess")
class DatabaseAccessTest {

    private static final String MAPPER_XML = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN" "https://mybatis.org/dtd/mybatis-3-mapper.dtd">
        <mapper namespace="%s">
        </mapper>
        """.formatted(DatabaseFixtures.XmlMapper.class.getName());

    @TempDir
    private Path folder;

    @Test
    @DisplayName("finds persistence types, Spring Data repositories, MyBatis mappers and the JDBC support of Spring")
    void shouldFindTheKindsOfAccess() throws IOException {
        Files.writeString(folder.resolve("mapper.xml"), MAPPER_XML);
        Files.writeString(folder.resolve("other.xml"), "<beans/>");

        final DatabaseUse use = read(List.of(folder)).orElseThrow();

        assertThat(use.access()).containsExactly(new Access("JPA", "JPA", 10), new Access("SPRING_DATA", "Spring Data", 20), new Access("MYBATIS", "MyBatis", 40), new Access("JDBC", "JDBC", 50));
        assertThat(use.accessText()).isEqualTo("JPA, Spring Data, MyBatis, JDBC");
        assertThat(use.evidence()).contains(TypeRef.of(DatabaseFixtures.OrderRow.class.getName()),
            TypeRef.of(DatabaseFixtures.OrderRows.class.getName()),
            TypeRef.of(DatabaseFixtures.AnnotatedMapper.class.getName()),
            TypeRef.of(DatabaseFixtures.JdbcOrders.class.getName()));
    }

    @Test
    @DisplayName("reads XML mappers from an archive")
    void shouldReadMappersFromArchive() throws IOException {
        final Path jar = folder.resolve("mappers.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("mapper.xml"));
            out.write(MAPPER_XML.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.closeEntry();
        }

        assertThat(read(List.of(jar, folder.resolve("missing")))).get().extracting(DatabaseUse::evidence)
            .asList().contains(TypeRef.of(DatabaseFixtures.XmlMapper.class.getName()));
    }

    @Test
    @DisplayName("finds no access in an application without database")
    void shouldFindNoAccess() {
        try (CodeTypes code = new CodeTypes(new AnalysisInput(List.of(SystemFixtureTypes.testClasses()), List.of(),
            null), "de.kimmlingen.dddlens.adapter.out.java.adaptermodel.nothing")) {
            assertThat(new DatabaseAccess(code, new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of())).read()).isEmpty();
        }
    }

    private static java.util.Optional<DatabaseUse> read(final List<Path> entries) {
        try (CodeTypes code = SystemFixtureTypes.open()) {
            return new DatabaseAccess(code, new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", entries)).read();
        }
    }
}
