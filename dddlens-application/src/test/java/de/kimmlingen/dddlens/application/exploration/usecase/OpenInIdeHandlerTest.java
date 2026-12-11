package de.kimmlingen.dddlens.application.exploration.usecase;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("OpenInIdeHandler")
class OpenInIdeHandlerTest {

    @Test
    @DisplayName("findet die Zeile der Deklaration, auch eines inneren Typs, und übergeht Kommentare")
    void shouldFindTheLineOfTheDeclaration() {
        final String text = String.join("\n", "package com.example;", "", "/**", " * The class Order of the shop.",
            " */", "// class Order is here", "public class Order {", "", "    record Line(int amount) {", "    }",
            "}");

        assertThat(OpenInIdeHandler.declarationLine(text, "com.example.Order")).isEqualTo(7);
        assertThat(OpenInIdeHandler.declarationLine(text, "com.example.Order$Line")).isEqualTo(9);
    }

    @Test
    @DisplayName("nimmt Zeile 1, wenn die Datei den Typ nicht deklariert")
    void shouldTakeTheFirstLineWithoutDeclaration() {
        assertThat(OpenInIdeHandler.declarationLine("class Orders {}\n", "com.example.Order")).isEqualTo(1);
        assertThat(OpenInIdeHandler.declarationLine("@interface Marker {}\nenum Kind {}\n", "x.Kind")).isEqualTo(2);
    }
}
