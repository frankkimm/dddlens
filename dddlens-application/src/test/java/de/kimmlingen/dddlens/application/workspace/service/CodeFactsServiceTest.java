package de.kimmlingen.dddlens.application.workspace.service;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.domain.model.CodeFacts;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CodeFactsServiceTest {

    @TempDir
    private Path module;

    @Test
    @DisplayName("Zählt Quelldateien und Zeilen mit Inhalt und nennt die größte Klasse mit ihrem Typnamen")
    void shouldCountSourceFilesAndLinesWithContent() throws IOException {
        final Path sources = module.resolve("src/main/java");
        write(sources.resolve("com/example/Order.java"), "package com.example;\n\n  \nclass Order {\n\tint id;\n}");
        write(sources.resolve("com/example/Id.kt"), "package com.example\r\n\r\nclass Id\r\n");
        write(sources.resolve("com/example/messages.properties"), "a=b\n");

        final CodeFacts facts = new CodeFactsService().collect(List.of(sources, module.resolve("missing")),
            List.of(module.resolve("target")));

        assertThat(facts.files()).isEqualTo(2);
        assertThat(facts.lines()).isEqualTo(6);
        assertThat(facts.largest()).extracting(CodeFacts.SourceFile::type, CodeFacts.SourceFile::lines)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("com.example.Order", 4L),
                org.assertj.core.groups.Tuple.tuple("com.example.Id", 2L));
    }

    @Test
    @DisplayName("Lässt erzeugten Code im Build-Ordner aus")
    void shouldLeaveOutGeneratedCode() throws IOException {
        final Path generated = module.resolve("target/generated-sources/openapi");
        write(generated.resolve("api/Model.java"), "class Model {}\n");
        final Path sources = module.resolve("src/main/java");
        write(sources.resolve("Main.java"), "class Main {}\n");

        final CodeFacts facts = new CodeFactsService().collect(List.of(sources, generated),
            List.of(module.resolve("target")));

        assertThat(facts.files()).isEqualTo(1);
        assertThat(facts.largest()).extracting(CodeFacts.SourceFile::type).containsExactly("Main");
    }

    private static void write(final Path file, final String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
