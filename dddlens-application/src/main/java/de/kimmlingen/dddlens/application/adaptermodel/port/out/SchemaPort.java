package de.kimmlingen.dddlens.application.adaptermodel.port.out;

import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.domain.adapter.ForeignKey;
import java.util.List;

/**
 * Reads the database schema of the analysed application.
 */
public interface SchemaPort {

    /**
     * Reads the foreign keys declared by the schema migrations below a class-path directory.
     *
     * @param input     class directories and archives to search
     * @param directory class-path directory of the migrations, e.g. {@code db/changelog}
     * @return the foreign keys still in effect, in order of their creation; empty without migrations
     */
    List<ForeignKey> foreignKeys(AnalysisInput input, String directory);
}
