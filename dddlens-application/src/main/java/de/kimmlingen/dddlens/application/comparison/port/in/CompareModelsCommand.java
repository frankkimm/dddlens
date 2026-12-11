package de.kimmlingen.dddlens.application.comparison.port.in;

import de.kimmlingen.dddlens.application.comparison.model.DiffOutput;
import de.kimmlingen.dddlens.application.comparison.model.ModelSource;
import de.kimmlingen.dddlens.domain.diff.DiffCondition;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * Input of {@link CompareModelsUseCase}.
 *
 * @param from       the older state
 * @param to         the newer state
 * @param conditions conditions for which the comparison counts as failed
 * @param output     where and how the result is written
 */
public record CompareModelsCommand(ModelSource from, ModelSource to, Set<DiffCondition> conditions,
        DiffOutput output) {

    /**
     * Validates and normalises the components.
     *
     * @param from       not {@code null}
     * @param to         not {@code null}
     * @param conditions conditions; {@code null} becomes empty
     * @param output     output; {@code null} returns the result only
     */
    public CompareModelsCommand {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        conditions = conditions == null || conditions.isEmpty() ? Set.of()
            : Collections.unmodifiableSet(EnumSet.copyOf(conditions));
        output = output == null ? DiffOutput.inMemory() : output;
    }
}
