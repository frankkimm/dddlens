package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.EditableText;
import de.kimmlingen.dddlens.application.model.NewApplication;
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
     * Creates a file that does not exist yet, completely or not at all.
     *
     * @param file the new file
     * @param text its text
     * @return the file as written
     * @throws de.kimmlingen.dddlens.application.error.DddlensException with {@code FILE_EXISTS} if it exists
     */
    EditableText create(Path file, String text);
}
