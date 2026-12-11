package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.recording.port.out.WorkspaceEditPort;
import de.kimmlingen.dddlens.application.wizard.model.NewApplication;
import de.kimmlingen.dddlens.application.wizard.model.NewFrontend;
import de.kimmlingen.dddlens.application.wizard.model.Wizard;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.system.ChannelUse;
import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.ApplicationContracts;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
    public String withPrefixes(final EditableText current, final String frontend,
            final List<PrefixMapping> prefixes) {
        final String flow = prefixes.stream().map(prefix -> "{ prefix: " + YamlConfigurationWriterAdapter.scalar(
            prefix.prefix()) + ", application: " + YamlConfigurationWriterAdapter.scalar(prefix.application())
            + (prefix.rewrite() == null ? "" : ", rewrite: \"" + prefix.rewrite().replace("\"", "") + "\"") + " }")
            .collect(Collectors.joining(", ", "[", "]"));
        final String changed;
        try {
            changed = YamlTextEditor.setItemValue(current.text(), "frontends", frontend, "prefixes", flow, "apis");
        } catch (final IllegalArgumentException | YAMLException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Cannot set the prefixes of " + frontend
                + " in " + current.file() + ": " + e.getMessage(), e);
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}. The descriptions are written as one flow list after {@code output}, or at the end of the
     * application.
     */
    @Override
    public String withApis(final EditableText current, final String application, final List<ApiSource> apis) {
        final List<ApiSource> all = new ArrayList<>(reader.parse(current.file(), current.text())
            .contracts(application).apis());
        final int before = all.size();
        apis.stream().filter(api -> !all.contains(api)).forEach(all::add);
        if (all.size() == before) {
            return current.text();
        }
        final String flow = all.stream().map(api -> switch (api.kind()) {
            case FILE -> YamlConfigurationWriterAdapter.scalar(api.location());
            case ARTIFACT -> "{ artifact: " + YamlConfigurationWriterAdapter.scalar(api.location()) + " }";
            case URL -> "{ url: " + YamlConfigurationWriterAdapter.scalar(api.location()) + " }";
        }).collect(Collectors.joining(", ", "[", "]"));
        final String changed;
        try {
            changed = YamlTextEditor.setItemValue(current.text(), "applications", application, "apis", flow,
                "output");
        } catch (final IllegalArgumentException | YAMLException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Cannot add descriptions to "
                + application + " in " + current.file() + ": " + e.getMessage(), e);
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}. The channels are written as one flow list after {@code apis}, or at the end of the application.
     */
    @Override
    public String withChannelAssignment(final EditableText current, final String application, final String key,
            final String contract) {
        final ApplicationContracts.ChannelDeclaration added = new ApplicationContracts.ChannelDeclaration(key,
            contract);
        final List<ApplicationContracts.ChannelDeclaration> channels = new ArrayList<>(
            reader.parse(current.file(), current.text()).contracts(application).channels());
        channels.removeIf(channel -> channel.key().equals(added.key()));
        channels.add(added);
        final String flow = channels.stream().map(channel -> "{ key: " + YamlConfigurationWriterAdapter.scalar(
            channel.key()) + ", contract: " + YamlConfigurationWriterAdapter.scalar(channel.contract()) + " }")
            .collect(Collectors.joining(", ", "[", "]"));
        final String changed;
        try {
            changed = YamlTextEditor.setItemValue(current.text(), "applications", application, "channels", flow,
                "apis");
        } catch (final IllegalArgumentException | YAMLException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Cannot assign channel " + key + " of "
                + application + " in " + current.file() + ": " + e.getMessage(), e);
        }
        check(current.file(), changed);
        return changed;
    }

    /**
     * {@inheritDoc}. The channels are written as one flow list after {@code kind}.
     */
    @Override
    public String withExternalChannel(final EditableText current, final String system, final boolean sends,
            final String contract, final String subscription) {
        final ChannelUse added = new ChannelUse(contract, subscription);
        final ExternalSystem external = reader.parse(current.file(), current.text()).external(system);
        if (external == null) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Unknown external system " + system
                + " in " + current.file());
        }
        final List<ChannelUse> uses = new ArrayList<>(sends ? external.sends() : external.receives());
        uses.removeIf(use -> use.contract().equals(added.contract()));
        uses.add(added);
        final String flow = uses.stream().map(use -> "{ contract: " + YamlConfigurationWriterAdapter.scalar(
            use.contract()) + (use.subscription() == null ? "" : ", subscription: "
                + YamlConfigurationWriterAdapter.scalar(use.subscription())) + " }")
            .collect(Collectors.joining(", ", "[", "]"));
        final String changed;
        try {
            changed = YamlTextEditor.setItemValue(current.text(), "externalSystems", system,
                sends ? "sends" : "receives", flow, "kind");
        } catch (final IllegalArgumentException | YAMLException e) {
            throw new DddlensException(DddlensException.INVALID_WORKSPACE, "Cannot declare channel " + contract
                + " of " + system + " in " + current.file() + ": " + e.getMessage(), e);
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
    public String withFrontends(final Path file, final String text, final List<NewFrontend> frontends) {
        if (frontends.isEmpty()) {
            return text;
        }
        final List<List<String>> items = frontends.stream().map(YamlWorkspaceEditAdapter::lines).toList();
        String changed;
        try {
            changed = YamlTextEditor.appendItems(text, "frontends", items);
        } catch (final IllegalArgumentException | YAMLException e) {
            // no section yet: a new one at the end
            final StringBuilder section = new StringBuilder(text.endsWith("\n") ? text : text + "\n")
                .append("frontends:\n");
            items.forEach(item -> section.append("  - ").append(String.join("\n    ", item)).append('\n'));
            changed = section.toString();
        }
        check(file, changed);
        return changed;
    }

    /** The lines of a frontend in the workspace file, without the dash of the list item. */
    private static List<String> lines(final NewFrontend frontend) {
        final List<String> lines = new ArrayList<>();
        lines.add("name: " + YamlConfigurationWriterAdapter.scalar(frontend.name()));
        lines.add("directory: " + YamlConfigurationWriterAdapter.scalar(frontend.directory()));
        list(lines, "apis", frontend.apis());
        final List<Wizard.Prefix> known = frontend.prefixes().stream().filter(prefix -> prefix.application() != null)
            .toList();
        if (!known.isEmpty()) {
            lines.add("prefixes:");
            for (final Wizard.Prefix prefix : known) {
                lines.add("  - { prefix: " + YamlConfigurationWriterAdapter.scalar(prefix.prefix()) + ", application: "
                    + YamlConfigurationWriterAdapter.scalar(prefix.application()) + (prefix.rewrite() == null ? ""
                        : ", rewrite: \"" + prefix.rewrite().replace("\"", "") + "\"") + " }");
            }
        }
        return lines;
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
