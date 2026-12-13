package de.kimmlingen.dddlens.adapter.in.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ServerLog")
class ServerLogTest {

    @TempDir
    private Path folder;

    @Test
    @DisplayName("schreibt Zeit, Stufe, Logger, Text und den Stacktrace einer Ursache je Meldung")
    void shouldWriteOneLinePerMessage() throws IOException {
        final Path file = folder.resolve("logs/server.log");
        final ServerLog.RotatingFile handler = new ServerLog.RotatingFile(file, 10_000, 3);
        handler.setFormatter(new ServerLog.LineFormat());
        final LogRecord record = new LogRecord(Level.SEVERE, "run {0} failed");
        record.setParameters(new Object[] {"r1"});
        record.setLoggerName("de.kimmlingen.dddlens.adapter.in.web.FullRuns");
        record.setThrown(new IllegalStateException("broken"));

        handler.publish(record);
        handler.close();

        final String text = Files.readString(file, StandardCharsets.UTF_8);
        assertThat(text).contains("SEVERE  FullRuns - run r1 failed").contains("IllegalStateException: broken");
        assertThat(ServerLog.tail(file, 1)).hasSize(1);
        assertThat(ServerLog.tail(folder.resolve("none.log"), 10)).isEmpty();
    }

    @Test
    @DisplayName("unterdrückt die Warnung des Maven-Resolvers zum fehlenden Hostnamen, Fehler bleiben sichtbar")
    void shouldSilenceTheWarningAboutAMissingHostName() {
        ServerLog.quiet();

        final Logger mapper = Logger.getLogger(
            "org.eclipse.aether.internal.impl.synccontext.named.DiscriminatingNameMapper");
        assertThat(mapper.isLoggable(Level.WARNING)).isFalse();
        assertThat(mapper.isLoggable(Level.SEVERE)).isTrue();
        assertThat(Logger.getLogger("io.javalin").isLoggable(Level.WARNING)).isTrue();
        assertThat(Logger.getLogger("io.javalin").isLoggable(Level.INFO)).isFalse();
    }

    @Test
    @DisplayName("benennt das Log ab der Grenze um und behält nur die gesetzte Zahl älterer Dateien")
    void shouldRotateTheLog() throws IOException {
        final Path file = folder.resolve("server.log");
        final ServerLog.RotatingFile handler = new ServerLog.RotatingFile(file, 100, 2);
        handler.setFormatter(new ServerLog.LineFormat());

        for (int index = 0; index < 12; index++) {
            final LogRecord record = new LogRecord(Level.INFO, "message number " + index + " of the test");
            record.setLoggerName("test");
            handler.publish(record);
        }
        handler.close();

        assertThat(file.resolveSibling("server.log.1")).exists();
        assertThat(file.resolveSibling("server.log.2")).exists();
        assertThat(file.resolveSibling("server.log.3")).doesNotExist();
        assertThat(Files.size(file)).isLessThan(200);
    }

    @Test
    @DisplayName("benennt ein Log, das beim Start schon zu groß ist, zuerst um")
    void shouldRotateALogThatIsTooLargeAtTheStart() throws IOException {
        final Path file = folder.resolve("server.log");
        Files.writeString(file, "x".repeat(500));

        new ServerLog.RotatingFile(file, 100, 3).close();

        assertThat(Files.size(file)).isZero();
        assertThat(Files.size(file.resolveSibling("server.log.1"))).isEqualTo(500);
    }
}
