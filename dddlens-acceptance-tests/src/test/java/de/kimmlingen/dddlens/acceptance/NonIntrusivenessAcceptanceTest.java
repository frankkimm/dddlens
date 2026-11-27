package de.kimmlingen.dddlens.acceptance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * dddlens never writes the class files of the analysed application; woven copies end up in the output directory.
 */
@DisplayName("Non-intrusiveness")
class NonIntrusivenessAcceptanceTest {

    @Test
    @DisplayName("leaves the analysed class files unchanged and writes woven copies separately")
    void shouldNotTouchAnalysedClasses() throws IOException, NoSuchAlgorithmException {
        // Classes are woven for the sequence diagrams only; this example has them switched on.
        final Path classes = Examples.classes("order-adapters");
        final Map<String, String> before = checksums(classes);

        Examples.run("order-adapters", "non-intrusive", false);

        assertThat(checksums(classes)).isEqualTo(before);
        assertThat(Examples.output("non-intrusive").resolve("enhanced-classes/com/example/shop/domain/Order.class"))
            .exists();
    }

    private static Map<String, String> checksums(final Path directory) throws IOException, NoSuchAlgorithmException {
        final Map<String, String> sums = new TreeMap<>();
        final MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (Stream<Path> files = Files.walk(directory)) {
            for (final Path file : files.filter(Files::isRegularFile).toList()) {
                sums.put(directory.relativize(file).toString(),
                    HexFormat.of().formatHex(digest.digest(Files.readAllBytes(file))));
            }
        }
        return sums;
    }
}
