package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.Objects;

/**
 * A type with equal roles whose details differ, e.g. another identity field. Such deviations do not lower the
 * agreement.
 *
 * @param type     the type
 * @param detail   name of the detail, e.g. {@code identity}
 * @param existing value with the existing configuration, empty if none
 * @param proposed value with the proposal, empty if none
 */
public record DetailDeviation(TypeRef type, String detail, String existing, String proposed) {

    /**
     * Validates the deviation.
     *
     * @param type     not {@code null}
     * @param detail   not {@code null}
     * @param existing {@code null} becomes empty
     * @param proposed {@code null} becomes empty
     */
    public DetailDeviation {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(detail, "detail");
        existing = existing == null ? "" : existing;
        proposed = proposed == null ? "" : proposed;
    }
}
