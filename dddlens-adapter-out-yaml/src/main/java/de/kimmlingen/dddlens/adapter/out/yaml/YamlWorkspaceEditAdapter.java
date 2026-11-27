package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.model.EditableText;
import de.kimmlingen.dddlens.application.model.NewApplication;
import de.kimmlingen.dddlens.application.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.yaml.snakeyaml.error.YAMLException;

/**
 * Sets the section {@code ui} of a workspace file with {@link YamlTextEditor}, checks the result with the reader of
 * workspace files and writes it only while the file has the content the change is based on.
 */
public class YamlWorkspaceEditAdapter implements WorkspaceEditPort {

    private final YamlConfigurationEditAdapter files = new YamlConfigurationEditAdapter();
    private final YamlWorkspaceAdapter reader = new YamlWorkspaceAdapter();

    /**
     * {@inheritDoc}.
     */
    @Override
    public EditableText read(final Path file) {
        try {
            return files.read(file);
        } catch (final DddlensException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, e.getMessage().replaceFirst("^\\S+ ", ""),
                e);
        }
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String withUi(final EditableText current, final UiSettings settings) {
        final List<String> lines = new ArrayList<>();
        lines.add("recording: " + settings.recording());
        lines.add("quickRun: " + settings.quickRun());
        if (settings.commitMessage() != null) {
            lines.add("commitMessage: " + YamlConfigurationWriterAdapter.scalar(settings.commitMessage()));
        }
        final String changed = YamlTextEditor.setSection(current.text(), "ui", lines, "applications");
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String withCheckouts(final EditableText current, final String checkouts) {
        final String changed = YamlTextEditor.setScalar(current.text(), "checkouts",
            checkouts == null ? null : YamlConfigurationWriterAdapter.scalar(checkouts), "applications");
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public EditableText write(final Path file, final String fingerprint, final String text) {
        return files.write(file, fingerprint, text);
    }

    /**
     * {@inheritDoc}. A commit goes after {@code directory} of the application.
     */
    @Override
    public String withCommits(final EditableText current, final Map<String, String> commits) {
        String changed = current.text();
        for (final Map.Entry<String, String> commit : commits.entrySet()) {
            changed = YamlTextEditor.setItemValue(changed, "applications", commit.getKey(), "commit",
                commit.getValue(), "directory");
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String withApplications(final EditableText current, final List<NewApplication> applications,
            final List<String> replaced) {
        final String changed;
        try {
            // appended first, so that the list never becomes empty while the replaced ones go
            changed = YamlTextEditor.removeItems(YamlTextEditor.appendItems(current.text(), "applications",
                applications.stream().map(YamlWorkspaceEditAdapter::lines).toList()), "applications", replaced);
        } catch (final IllegalArgumentException | YAMLException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Cannot add to workspace file "
                + current.file() + ": " + e.getMessage(), e);
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public String newWorkspace(final Path file, final List<NewApplication> applications) {
        final StringBuilder text = new StringBuilder("# Workspace of dddlens, created by the wizard of the web UI\n")
            .append("version: 1\napplications:\n");
        for (final NewApplication application : applications) {
            text.append("  - ").append(String.join("\n    ", lines(application))).append('\n');
        }
        check(file, text.toString());
        return text.toString();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public EditableText create(final Path file, final String text) {
        try {
            final Path directory = file.toAbsolutePath().getParent();
            Files.createDirectories(directory);
            final Path temporary = Files.createTempFile(directory, ".dddlens-", ".yaml");
            try {
                Files.writeString(temporary, text, StandardCharsets.UTF_8);
                // no replacing: a file that appeared in the meantime stays
                Files.move(temporary, file);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return read(file);
        } catch (final FileAlreadyExistsException e) {
            throw new DddlensException(DddlensException.FILE_EXISTS, file + " exists already.", e);
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write workspace file " + file + ": "
                + e.getMessage(), e);
        }
    }

    /** The lines of an application in the workspace file, without the dash of the list item. */
    private static List<String> lines(final NewApplication application) {
        final List<String> lines = new ArrayList<>();
        lines.add("name: " + YamlConfigurationWriterAdapter.scalar(application.name()));
        if (application.version() != null) {
            lines.add("version: " + YamlConfigurationWriterAdapter.scalar(application.version()));
        }
        if (application.repositoryUrl() != null) {
            lines.add("repository:");
            lines.add("  url: " + YamlConfigurationWriterAdapter.scalar(application.repositoryUrl()));
            lines.add(application.commit() != null ? "  commit: " + application.commit()
                : "  tag: " + YamlConfigurationWriterAdapter.scalar(application.tag()));
        }
        if (application.directory() != null) {
            lines.add("directory: " + YamlConfigurationWriterAdapter.scalar(application.directory()));
        }
        lines.add("source: " + application.source());
        lines.add("config: " + YamlConfigurationWriterAdapter.scalar(application.config()));
        lines.add("output: " + YamlConfigurationWriterAdapter.scalar(application.output()));
        list(lines, "analysis", application.analysis());
        list(lines, "classpath", application.classpath());
        if (application.buildCommand() != null) {
            lines.add("build:");
            lines.add("  directory: " + YamlConfigurationWriterAdapter.scalar(application.buildDirectory()));
            lines.add("  command: " + YamlConfigurationWriterAdapter.scalar(application.buildCommand()));
        }
        return lines;
    }

    private static void list(final List<String> lines, final String key, final List<String> values) {
        if (!values.isEmpty()) {
            lines.add(key + ":");
            values.forEach(value -> lines.add("  - " + YamlConfigurationWriterAdapter.scalar(value)));
        }
    }

    /**
     * Reads the changed content as a workspace in the place of the file, so that relative paths resolve as there.
     */
    private void check(final Path file, final String text) {
        try {
            // a new workspace may lie in a folder that saving creates anyway; relative paths need the right place
            Files.createDirectories(file.toAbsolutePath().getParent());
            final Path probe = Files.createTempFile(file.toAbsolutePath().getParent(), ".dddlens-check-", ".yaml");
            try {
                Files.writeString(probe, text, StandardCharsets.UTF_8);
                reader.load(probe);
            } finally {
                Files.deleteIfExists(probe);
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot check workspace file " + file + ": "
                + e.getMessage(), e);
        }
    }
}
