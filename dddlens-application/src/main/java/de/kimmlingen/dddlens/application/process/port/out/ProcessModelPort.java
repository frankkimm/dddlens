package de.kimmlingen.dddlens.application.process.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.ProcessModelSource;
import de.kimmlingen.dddlens.domain.process.ProcessModel;
import java.nio.file.Path;
import java.util.List;

/**
 * Finds and reads the process models of an application: among the entries of its analysis (folders of classes and
 * resources, archives) and in further sources the workspace names (files, folders, archives).
 */
public interface ProcessModelPort {

    /**
     * Finds and reads the models.
     *
     * @param application name of the application, for the origin of the models
     * @param entries     entries of the analysis: folders and archives
     * @param further     further sources
     * @return the models read and the files that could not be read
     */
    ModelsRead read(String application, List<Path> entries, List<ProcessModelSource> further);

    /**
     * Finds and reads the models; a model found among classes compiled elsewhere, e.g. from the sources in a
     * temporary folder, names its file among the resources of the project.
     *
     * @param application name of the application, for the origin of the models
     * @param entries     entries of the analysis: folders and archives
     * @param further     further sources
     * @param project     folder of the project, to find the sources of compiled files in; {@code null} if unknown
     * @return the models read and the files that could not be read
     */
    default ModelsRead read(final String application, final List<Path> entries,
            final List<ProcessModelSource> further, final Path project) {
        return read(application, entries, further);
    }

    /**
     * A model file that could not be read.
     *
     * @param path   path of the file as shown
     * @param reason why, as text
     */
    record Unreadable(String path, String reason) {
    }

    /**
     * What was read.
     *
     * @param models     the models, sorted by origin and path
     * @param unreadable files that could not be read
     */
    record ModelsRead(List<ProcessModel> models, List<Unreadable> unreadable) {

        /** Nothing found. */
        public static final ModelsRead NONE = new ModelsRead(null, null);

        /**
         * Copies the lists.
         *
         * @param models     models; {@code null} becomes empty
         * @param unreadable unreadable files; {@code null} becomes empty
         */
        public ModelsRead {
            models = models == null ? List.of() : List.copyOf(models);
            unreadable = unreadable == null ? List.of() : List.copyOf(unreadable);
        }
    }
}
