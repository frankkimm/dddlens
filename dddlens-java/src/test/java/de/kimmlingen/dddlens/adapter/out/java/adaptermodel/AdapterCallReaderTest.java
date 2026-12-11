package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdapterCallReaderTest {

    /** Adapter whose port method leaves the sending to a private helper. */
    static final class Sender {

        private final List<String> sent = new ArrayList<>();

        public void sendRun(final List<String> entries) {
            entries.forEach(this::send);
        }

        private void send(final String entry) {
            sent.add(entry.trim());
        }
    }

    private static byte[] classFile() throws IOException {
        try (InputStream in = Sender.class.getResourceAsStream("AdapterCallReaderTest$Sender.class")) {
            return in.readAllBytes();
        }
    }

    @Test
    @DisplayName("names the own helper methods a method reaches, but not the calls to other classes")
    void shouldNameReachedOwnMethods() throws IOException {
        assertThat(AdapterCallReader.ownMethods(classFile(), "sendRun", 1)).extracting(AdapterCallReader.Call::method)
            .containsExactly("send");
        assertThat(AdapterCallReader.calls(classFile(), "sendRun", 1)).extracting(AdapterCallReader.Call::method)
            .contains("forEach", "trim", "add").doesNotContain("send");
        assertThat(AdapterCallReader.ownMethods(classFile(), "missing", -1)).isEmpty();
    }
}
