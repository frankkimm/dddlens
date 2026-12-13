package de.kimmlingen.dddlens.application.recording.port.out;

import de.kimmlingen.dddlens.application.correction.model.EditableText;
import de.kimmlingen.dddlens.application.wizard.model.NewApplication;
import de.kimmlingen.dddlens.application.wizard.model.NewFrontend;
import de.kimmlingen.dddlens.domain.api.PrefixMapping;
import de.kimmlingen.dddlens.domain.deployment.DeploymentSettings;
import de.kimmlingen.dddlens.domain.workspace.ApiSource;
import de.kimmlingen.dddlens.domain.workspace.UiSettings;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Changes the section {@code ui} of a workspace file as text, so that everything else in it stays as it is.
 */
public interface WorkspaceEditPort {

    /**
     * Reads a workspace file for a change.
     *
     * @param file the file
     * @return its content with fingerprint
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_WORKSPACE} if it cannot be read
     */
    EditableText read(Path file);

    /**
     * Sets the section {@code ui} and checks that the result is a valid workspace file; nothing is written.
     *
     * @param current  the content as read
     * @param settings the settings of the web UI
     * @return the changed content
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_WORKSPACE} if the result is invalid
     */
    String withUi(EditableText current, UiSettings settings);

    /**
     * Sets the folder for copies and fetched repositories, or removes it for the default, and checks that the result
     * is a valid workspace file; nothing is written.
     *
     * @param current   the workspace file as read
     * @param checkouts the folder as written into the file, relative to it or absolute; {@code null} for the default
     * @return the changed text
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *         {@link de.kimmlingen.dddlens.application.error.DddlensException#INVALID_WORKSPACE} if the result is no
     *         valid workspace file
     */
    String withCheckouts(EditableText current, String checkouts);

    /**
     * Switches fetching the missing dependencies of charts during runs on or off in the section {@code deployments}.
     *
     * @param current the file as read
     * @param build   {@code true} to fetch them, which is the default and leaves the key out
     * @return the new text, comments and order kept
     */
    String withBuildDependencies(EditableText current, boolean build);

    /**
     * Writes new content while the file still has the content it was read with.
     *
     * @param file        the file
     * @param fingerprint fingerprint of the content the change is based on
     * @param text        the new content
     * @return the content now in the file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with
     *     {@link de.kimmlingen.dddlens.application.error.DddlensException#FILE_CHANGED} if the file changed since
     */
    EditableText write(Path file, String fingerprint, String text);

    /**
     * Appends applications to the list of a workspace file and removes replaced ones; comments and everything else
     * stay as they are.
     *
     * @param current      the file as it is
     * @param applications the new applications
     * @param replaced     names of applications the new ones replace
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid, e.g. a name is taken
     */
    String withApplications(EditableText current, List<NewApplication> applications, List<String> replaced);

    /**
     * Sets the fixed commit of applications with a project directory; comments and everything else stay as they are.
     *
     * @param current the file as it is
     * @param commits full commit by name of the application
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withCommits(EditableText current, Map<String, String> commits);

    /**
     * Writes the text of a new workspace file.
     *
     * @param file         where it will lie, to check relative paths
     * @param applications its applications
     * @return the text, checked to be a valid workspace file
     */
    String newWorkspace(Path file, List<NewApplication> applications);

    /**
     * Adds frontends to the text of a workspace file, as a new section {@code frontends} if it has none.
     *
     * @param file      where the file lies, to check relative paths
     * @param text      the text of the file
     * @param frontends the frontends
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withFrontends(Path file, String text, List<NewFrontend> frontends);

    /**
     * Adds sources of deliveries to the text of a workspace file as a new section {@code deployments}; a file that
     * has the section already stays as it is.
     *
     * @param file    where the file lies, to check relative paths
     * @param text    the text of the file
     * @param sources the sources of deliveries
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withDeployments(Path file, String text, List<DeploymentSettings.Source> sources);

    /**
     * Sets the prefixes of a frontend of a workspace file; the other keys of the frontend and their comments stay.
     *
     * @param current  the file as read
     * @param frontend the name of the frontend
     * @param prefixes its prefixes
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withPrefixes(EditableText current, String frontend, List<PrefixMapping> prefixes);

    /**
     * Assigns a channel of an application to a contract channel; an earlier assignment of the same key is replaced,
     * the other keys of the application and their comments stay.
     *
     * @param current     the file as read
     * @param application the name of the application
     * @param key         configuration key or constant name of the channel in the code
     * @param contract    the contract channel, {@code channel} or {@code specification#channel}
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withChannelAssignment(EditableText current, String application, String key, String contract);

    /**
     * Adds descriptions of interfaces to the entry {@code apis} of an application; descriptions it lists already stay
     * as they are.
     *
     * @param current     the file as read
     * @param application the name of the application
     * @param apis        the descriptions to add: files relative to the workspace file, jars by coordinate
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withApis(EditableText current, String application, List<ApiSource> apis);

    /**
     * Adds images and charts to the entry {@code deployment} of an application, so that its deliveries are assigned to
     * it; names it lists already stay as they are.
     *
     * @param current     the file as read
     * @param application the name of the application
     * @param images      names of images to add
     * @param charts      paths or names of charts to add
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withDeploymentHints(EditableText current, String application, List<String> images, List<String> charts);

    /**
     * Declares a contract channel an external system sends to or receives from; an earlier declaration of the same
     * channel in the same direction is replaced.
     *
     * @param current      the file as read
     * @param system       the name of the external system
     * @param sends        {@code true} for {@code sends}, {@code false} for {@code receives}
     * @param contract     the contract channel, {@code channel} or {@code specification#channel}
     * @param subscription the subscription the system reads through, or {@code null}
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withExternalChannel(EditableText current, String system, boolean sends, String contract,
            String subscription);

    /**
     * Adds a further source of process models to the entry {@code processes} of an application; an equal entry is
     * not added twice, the other entries and the comments of the file stay.
     *
     * @param current     the file as read
     * @param application the name of the application
     * @param source      the source as written in the file: a path relative to the workspace file, or a map with
     *                    {@code repository} ({@code url} and {@code commit} or {@code tag}) and {@code directory}, or
     *                    with {@code artifact}
     * @return the changed text, checked to be a valid workspace file
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code INVALID_WORKSPACE} if the result
     *                                                                   is not valid
     */
    String withProcessSource(EditableText current, String application, Object source);

    /**
     * Creates a file that does not exist yet, completely or not at all.
     *
     * @param file the new file
     * @param text its text
     * @return the file as written
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code FILE_EXISTS} if it exists
     */
    EditableText create(Path file, String text);
}
