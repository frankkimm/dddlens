package de.kimmlingen.dddlens.application.exploration.model;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Where quick runs keep their outputs: in a folder of the system for temporary files, one per workspace and
 * application, so that the outputs of the full runs in the workspace stay untouched until the next full run.
 */
public final class QuickRunOutputs {

    private QuickRunOutputs() {
    }

    /**
     * Returns the output folder of the quick runs of an application.
     *
     * @param workspaceFile the workspace file
     * @param application   name of the application
     * @return the folder; it need not exist
     */
    public static Path directory(final Path workspaceFile, final String application) {
        final String key = workspaceFile.toAbsolutePath().normalize().toString();
        return Path.of(System.getProperty("java.io.tmpdir"), "dddlens-ui", hash(key), "quick", application);
    }

    private static String hash(final String text) {
        try {
            final byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }
}
