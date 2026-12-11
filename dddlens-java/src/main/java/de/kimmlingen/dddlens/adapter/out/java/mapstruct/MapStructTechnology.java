package de.kimmlingen.dddlens.adapter.out.java.mapstruct;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.List;

/**
 * MapStruct: mapper interfaces ({@code @Mapper}), the mappers they include ({@code uses}) and the target parameter
 * of {@code void} mapping methods ({@code @MappingTarget}).
 */
public class MapStructTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-mapstruct";

    private static final String MAPPER = "org.mapstruct.Mapper";

    private static final String MAPPING_TARGET = "org.mapstruct.MappingTarget";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public MapStructTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public boolean mapper(final JavaType type) {
        return type.annotated(MAPPER);
    }

    @Override
    public List<String> mapperUses(final JavaType mapper) {
        return mapper.annotation(MAPPER).map(annotation -> annotation.types("uses")).orElse(List.of());
    }

    @Override
    public boolean mappingTarget(final JavaParameter parameter) {
        return parameter.annotated(MAPPING_TARGET);
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.mapstruct", LibraryGroup.MAPPING).frameworks("org.mapstruct.");
    }
}
