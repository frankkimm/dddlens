package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.correction.port.out.ConfigurationEditPort;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.correction.ConfigurationChange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.yaml.snakeyaml.error.MarkedYAMLException;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Changes a {@code dddlens.yaml} as text with {@link YamlTextEditor}, checks the result with the reader of the
 * configuration and writes it only while the file has the content the change is based on.
 */
public class YamlConfigurationEditAdapter implements ConfigurationEditPort {

    private final YamlConfigurationAdapter reader = new YamlConfigurationAdapter();

    /**
     * {@inheritDoc}.
     */
    @Override
    public EditableText read(final Path file) {
        try {
            final byte[] bytes = Files.readAllBytes(file);
            return new EditableText(file, new String(bytes, StandardCharsets.UTF_8), fingerprint(bytes),
                Files.getLastModifiedTime(file).toInstant());
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "Cannot read configuration " + file
                + ": " + e.getMessage(), e);
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String edit(final EditableText current, final ConfigurationChange change) {
        final String changed;
        try {
            changed = YamlTextEditor.apply(current.text(), change);
        } catch (final MarkedYAMLException e) {
            final var mark = e.getProblemMark();
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "Invalid configuration "
                + current.file() + (mark == null ? "" : " at line " + (mark.getLine() + 1) + ", column "
                + (mark.getColumn() + 1)) + ": " + e.getProblem(), e);
        } catch (final YAMLException | IllegalArgumentException e) {
            throw new DddlensException(DddlensException.INVALID_CONFIGURATION, "Cannot change configuration "
                + current.file() + ": " + e.getMessage(), e);
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public EditableText write(final Path file, final String fingerprint, final String text) {
        final EditableText now = read(file);
        if (!now.fingerprint().equals(fingerprint)) {
            throw new DddlensException(DddlensException.FILE_CHANGED, "Not saved: " + file
                + " was changed outside at " + now.modified() + ".");
        }
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try {
            final Path temporary = Files.createTempFile(file.toAbsolutePath().getParent(), ".dddlens-", ".yaml");
            try {
                Files.write(temporary, bytes);
                move(temporary, file);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return new EditableText(file, text, fingerprint(bytes), Files.getLastModifiedTime(file).toInstant());
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write configuration " + file + ": "
                + e.getMessage(), e);
        }
    }

    /**
     * Reads the changed content as a configuration, so that a change never leaves an invalid file.
     */
    /**
     * {@inheritDoc}.
     */
    @Override
    public DddlensConfiguration configuration(final Path file, final String text) {
        return check(file, text);
    }

    /**
     * Reads content as the configuration it would be in the place of the file, so that relative paths resolve as
     * there; the probe file next to it is removed at once.
     */
    private DddlensConfiguration check(final Path file, final String text) {
        try {
            final Path probe = Files.createTempFile(file.toAbsolutePath().getParent(), ".dddlens-check-", ".yaml");
            try {
                Files.writeString(probe, text, StandardCharsets.UTF_8);
                return reader.load(probe);
            } catch (final DddlensException e) {
                throw new DddlensException(e.code(), e.getMessage()
                    .replace(probe.getFileName().toString(), file.toString())
                    .replaceFirst("^" + e.code() + " ", ""), e);
            } finally {
                Files.deleteIfExists(probe);
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot check configuration " + file + ": "
                + e.getMessage(), e);
        }
    }

    private static void move(final Path from, final Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (final AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String fingerprint(final byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (final NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }
}
