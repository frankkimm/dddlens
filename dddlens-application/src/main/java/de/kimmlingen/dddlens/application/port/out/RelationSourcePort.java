package de.kimmlingen.dddlens.application.port.out;

import de.kimmlingen.dddlens.application.model.SourceContext;
import de.kimmlingen.dddlens.domain.model.Relation;
import java.util.List;

/**
 * Source of relations between types (fields, frameworks, method calls, database migrations).
 */
public interface RelationSourcePort {

    /**
     * Contributes relations between types of the inventory.
     *
     * @param context configuration, types and class input
     * @return the relations
     */
    List<Relation> contribute(SourceContext context);
}
