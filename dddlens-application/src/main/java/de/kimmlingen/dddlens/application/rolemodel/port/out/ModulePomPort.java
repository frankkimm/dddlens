package de.kimmlingen.dddlens.application.rolemodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.ModulePom;
import java.util.Collection;
import java.util.Map;

/**
 * Reads the POM next to an analysed entry: {@code <module>/pom.xml} for a class directory
 * {@code <module>/target/classes}, the {@code .pom} file next to an archive. For a class directory it also reads the
 * aggregating POMs above the module.
 */
public interface ModulePomPort {

    /**
     * Name of a file next to the POM of a class directory that names the folder of the module in its project, as
     * written by the compilation of sources into a folder of its own; the aggregating POMs are read above that folder.
     */
    String MODULE_DIRECTORY_FILE = "dddlens-module-directory.txt";

    /**
     * Reads the POMs of the analysed entries.
     *
     * @param origins the analysed entries, as the types name their origin
     * @return the POM per entry; entries without a readable POM are missing
     */
    Map<String, ModulePom> read(Collection<String> origins);
}
