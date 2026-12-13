package de.kimmlingen.dddlens.adapter.out.java.quarkus;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTypeRef;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Quarkus Panache: repositories and entities of Hibernate ORM and MongoDB with Panache; a repository over
 * {@code PanacheRepository<Entity>} manages that entity.
 */
public class QuarkusTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-quarkus";

    /** The access through Panache. */
    public static final Access ACCESS = new Access("PANACHE", "Panache", 30);

    private static final List<String> PACKAGES = List.of("io.quarkus.hibernate.orm.panache.",
        "io.quarkus.mongodb.panache.");

    private static final Set<String> REPOSITORIES = Set.of("io.quarkus.hibernate.orm.panache.PanacheRepositoryBase",
        "io.quarkus.hibernate.orm.panache.PanacheRepository");

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public QuarkusTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        for (final String supertype : code.allSupertypes(type)) {
            if (PACKAGES.stream().anyMatch(supertype::startsWith)) {
                return Optional.of(ACCESS);
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<JavaType> managedEntity(final JavaType repository, final JavaCode code) {
        for (final JavaTypeRef supertype : repository.interfaces()) {
            if (REPOSITORIES.contains(supertype.name()) && !supertype.arguments().isEmpty()) {
                final String entity = supertype.arguments().getFirst().name();
                return code.find(entity).or(() -> code.describe(entity));
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean repository(final JavaType type, final JavaCode code) {
        return code.allSupertypes(type).stream().anyMatch(REPOSITORIES::contains);
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("io.quarkus", LibraryGroup.FRAMEWORK).frameworks("io.quarkus.")
            // health, metrics, interface description and Dev UI under the non-application root
            .management("/q/");
    }
}
