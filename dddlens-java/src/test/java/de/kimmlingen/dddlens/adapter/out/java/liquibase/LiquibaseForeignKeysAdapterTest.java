package de.kimmlingen.dddlens.adapter.out.java.liquibase;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("LiquibaseForeignKeysAdapter")
class LiquibaseForeignKeysAdapterTest {

    private static final String SCHEMA = """
        databaseChangeLog:
          - changeSet:
              id: 1
              changes:
                - addForeignKeyConstraint:
                    constraintName: fk_line_order
                    baseTableName: ORDER_LINE
                    baseColumnNames: order_id
                    referencedTableName: orders
                    referencedColumnNames: id
                - addForeignKeyConstraint:
                    constraintName: fk_old
                    baseTableName: order_line
                    baseColumnNames: old_id
                    referencedTableName: old
                    referencedColumnNames: id
        """;

    private static final String DROP = """
        <?xml version="1.0" encoding="UTF-8"?>
        <databaseChangeLog xmlns="http://www.liquibase.org/xml/ns/dbchangelog">
          <changeSet id="2" author="test">
            <dropForeignKeyConstraint baseTableName="order_line" constraintName="fk_old"/>
            <addForeignKeyConstraint constraintName="fk_payment_order" baseTableName="payment"
                baseColumnNames="order_id" referencedTableName="orders" referencedColumnNames="id"/>
          </changeSet>
        </databaseChangeLog>
        """;

    private final LiquibaseForeignKeysAdapter adapter = new LiquibaseForeignKeysAdapter();

    @TempDir
    private Path directory;

    @Test
    @DisplayName("reads foreign keys from YAML and XML in a class directory and applies later drops")
    void shouldReadDirectory() throws IOException {
        final Path changelogs = Files.createDirectories(directory.resolve("classes/db/changelog"));
        Files.writeString(changelogs.resolve("001-schema.yaml"), SCHEMA);
        Files.writeString(changelogs.resolve("002-drop.xml"), DROP);

        final var keys = adapter.foreignKeys(new AnalysisInput(List.of(directory.resolve("classes")), List.of()),
            "db/changelog");

        assertThat(keys).containsExactly(
            new ForeignKey("fk_line_order", "order_line", "order_id", "orders", "id"),
            new ForeignKey("fk_payment_order", "payment", "order_id", "orders", "id"));
    }

    @Test
    @DisplayName("reads changelogs from an archive")
    void shouldReadArchive() throws IOException {
        final Path archive = directory.resolve("schema.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            write(zip, "db/changelog/001-schema.yaml", SCHEMA);
            write(zip, "db/changelog/002-drop.xml", DROP);
            write(zip, "other/003-ignored.xml", DROP.replace("payment", "ignored"));
        }

        final var keys = adapter.foreignKeys(new AnalysisInput(List.of(archive), List.of()), "/db/changelog/");

        assertThat(keys).extracting(ForeignKey::name).containsExactly("fk_line_order", "fk_payment_order");
    }

    @Test
    @DisplayName("returns no foreign keys without changelogs or without a configured directory")
    void shouldReturnEmptyListWithoutChangelogs() {
        final var input = new AnalysisInput(List.of(directory.resolve("missing")), List.of());

        assertThat(adapter.foreignKeys(input, "db/changelog")).isEmpty();
        assertThat(adapter.foreignKeys(input, null)).isEmpty();
    }

    private static void write(final ZipOutputStream zip, final String name, final String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
