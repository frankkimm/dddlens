package de.kimmlingen.dddlens.adapter.out.java.spring.data;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.Optional;

/**
 * Spring Data: repositories by {@code @RepositoryDefinition}, by the supertype {@code Repository} or by a supertype
 * of Spring Data whose name ends with {@code Repository}.
 */
public class SpringDataTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-spring-data";

    /** The access through repositories of Spring Data. */
    public static final Access ACCESS = new Access("SPRING_DATA", "Spring Data", 20);

    private static final String DATA = "org.springframework.data.";

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public SpringDataTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        if (type.annotated(DATA + "repository.RepositoryDefinition")) {
            return Optional.of(ACCESS);
        }
        for (final String supertype : code.allSupertypes(type)) {
            if (supertype.startsWith(DATA + "repository.Repository")
                || supertype.startsWith(DATA) && supertype.endsWith("Repository")) {
                return Optional.of(ACCESS);
            }
        }
        return Optional.empty();
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("org.springframework.boot:spring-boot-starter-data-jpa", LibraryGroup.PERSISTENCE)
            .library("org.springframework.data", LibraryGroup.PERSISTENCE)
            .persistenceLibrary(DATA, "spring-data");
    }
}
