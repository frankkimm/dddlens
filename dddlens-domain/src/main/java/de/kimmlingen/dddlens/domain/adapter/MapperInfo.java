package de.kimmlingen.dddlens.domain.adapter;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.List;
import java.util.Objects;

/**
 * Mapper between types of different layers.
 *
 * @param mapper     the mapper
 * @param simpleName simple name
 * @param uses       further mappers this mapper delegates to
 * @param mappings   mappings of the methods of the mapper, in declaration order
 */
public record MapperInfo(TypeRef mapper, String simpleName, List<TypeRef> uses, List<TypeMapping> mappings) {

    /**
     * Validates the components and copies the lists.
     *
     * @param mapper     the mapper
     * @param simpleName simple name
     * @param uses       used mappers; {@code null} becomes empty
     * @param mappings   mappings; {@code null} becomes empty
     */
    public MapperInfo {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(simpleName, "simpleName");
        uses = uses == null ? List.of() : List.copyOf(uses);
        mappings = mappings == null ? List.of() : List.copyOf(mappings);
    }

    /**
     * Mapping of one type to another.
     *
     * @param source type mapped from
     * @param target type mapped to
     */
    public record TypeMapping(TypeRef source, TypeRef target) {

        /**
         * Validates the components.
         *
         * @param source source type
         * @param target target type
         */
        public TypeMapping {
            Objects.requireNonNull(source, "source");
            Objects.requireNonNull(target, "target");
        }
    }
}
