package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.port.out.EnhancementPort;
import de.kimmlingen.dddlens.domain.diagram.EnhancementPlan;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.ResolvedRole;
import io.domainlifecycles.domain.types.Entity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.MemberAttributeExtension;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.pool.TypePool;

/**
 * Weaves DomainLifeCycles marker interfaces (with type arguments) into copies of the classes of an
 * {@link EnhancementPlan}. The copies are written to {@link RenderingEnvironment#enhancedClasses()}; original class
 * files are never written. Only interfaces and the identity annotation are added, no methods: the copies are meant
 * for reflection, not for execution.
 */
public class EnhancementAdapter implements EnhancementPort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public void enhance(final EnhancementPlan plan, final ArchitectureModel model,
            final RenderingEnvironment environment) {
        final Path target = environment.enhancedClasses();
        clean(target);
        if (plan.isEmpty()) {
            return;
        }
        try (ClassFileLocator locator = new ClassFileLocator.Compound(ClassFiles.locator(environment.input()),
            ClassFileLocator.ForClassLoader.of(EnhancementAdapter.class.getClassLoader()))) {
            final TypePool pool = TypePool.Default.of(locator);
            for (final var entry : plan.entries().entrySet()) {
                weave(pool, locator, entry.getKey(), entry.getValue(), model, target);
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot write enhanced classes to " + target,
                e);
        }
    }

    private static void weave(final TypePool pool, final ClassFileLocator locator, final TypeRef type,
            final ResolvedRole role, final ArchitectureModel model, final Path target) throws IOException {
        final TypeDescription description = pool.describe(type.qualifiedName()).resolve();
        final TypeDescription.Generic marker = marker(pool, type, role, model);
        if (marker == null) {
            return;
        }
        DynamicType.Builder<?> builder = new ByteBuddy().redefine(description, locator).implement(marker);
        final String identityField = role.details().identityField();
        if (identityField != null && description.getDeclaredFields().stream()
            .anyMatch(field -> field.getName().equals(identityField))) {
            builder = builder.visit(new MemberAttributeExtension.ForField()
                .annotate(AnnotationDescription.Builder.ofType(Entity.Id.class).build())
                .on(ElementMatchers.named(identityField)));
        }
        try (DynamicType.Unloaded<?> woven = builder.make()) {
            woven.saveIn(target.toFile());
        }
    }

    private static TypeDescription.Generic marker(final TypePool pool, final TypeRef type, final ResolvedRole role,
            final ArchitectureModel model) {
        final Class<?> marker = DlcMarkers.BY_ROLE.get(role.role());
        if (marker == null) {
            return null;
        }
        final TypeDescription raw = TypeDescription.ForLoadedType.of(marker);
        return switch (role.role()) {
            case AGGREGATE_ROOT, ENTITY -> {
                final TypeRef identity = identityType(model, type, role);
                yield identity == null ? null : parameterized(raw, describe(pool, identity));
            }
            case IDENTITY -> {
                final TypeRef value = role.details().valueType() != null ? role.details().valueType()
                    : singleFieldType(model.types().get(type));
                yield value == null ? null : parameterized(raw, describe(pool, value));
            }
            case REPOSITORY -> {
                final TypeRef aggregate = role.details().aggregate();
                final TypeRef identity = aggregate == null ? null
                    : identityType(model, aggregate, model.rolesOf(aggregate).ddd());
                yield identity == null ? null
                    : parameterized(raw, describe(pool, identity), describe(pool, aggregate));
            }
            case QUERY_HANDLER -> role.details().readModel() == null ? null
                : parameterized(raw, describe(pool, role.details().readModel()));
            default -> TypeDescription.Generic.OfNonGenericType.ForLoadedType.of(marker);
        };
    }

    private static TypeRef identityType(final ArchitectureModel model, final TypeRef type, final ResolvedRole role) {
        if (role == null || role.details().identityField() == null) {
            return null;
        }
        final TypeInfo info = model.types().get(type);
        final FieldInfo field = info == null ? null : info.field(role.details().identityField());
        return field == null ? null : field.type();
    }

    private static TypeRef singleFieldType(final TypeInfo info) {
        if (info == null || info.fields().size() != 1) {
            return null;
        }
        return info.fields().getFirst().type();
    }

    private static TypeDescription describe(final TypePool pool, final TypeRef type) {
        final String name = boxed(type.qualifiedName());
        final TypePool.Resolution resolution = pool.describe(name);
        return resolution.isResolved() ? resolution.resolve() : TypeDescription.ForLoadedType.of(Object.class);
    }

    private static String boxed(final String name) {
        return switch (name) {
            case "int" -> Integer.class.getName();
            case "long" -> Long.class.getName();
            case "short" -> Short.class.getName();
            case "byte" -> Byte.class.getName();
            case "char" -> Character.class.getName();
            case "boolean" -> Boolean.class.getName();
            case "double" -> Double.class.getName();
            case "float" -> Float.class.getName();
            default -> name;
        };
    }

    private static TypeDescription.Generic parameterized(final TypeDescription raw,
            final TypeDescription... arguments) {
        return TypeDescription.Generic.Builder.parameterizedType(raw, List.of(arguments)).build();
    }

    private static void clean(final Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> files = Files.walk(directory)) {
            for (final Path file : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(file);
            }
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.OUTPUT_FAILED, "Cannot clean " + directory, e);
        }
    }
}
