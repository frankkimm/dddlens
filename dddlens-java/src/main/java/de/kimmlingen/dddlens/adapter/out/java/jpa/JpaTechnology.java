package de.kimmlingen.dddlens.adapter.out.java.jpa;

import de.kimmlingen.dddlens.adapter.out.java.api.EntityMapping;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTypeRef;
import de.kimmlingen.dddlens.domain.adapter.DatabaseUse.Access;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.CollectionTable;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EmbeddedKey;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityMember;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.EntityPart;
import de.kimmlingen.dddlens.domain.adapter.PersistenceEntity.MemberKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.LibraryGroup;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Jakarta (and Java) Persistence: persistence types with their tables and columns, and the calls of the entity
 * manager and its queries.
 */
public class JpaTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-jpa";

    /** The access through persistence types. */
    public static final Access ACCESS = new Access("JPA", "JPA", 10);

    private static final String JPA = "jakarta.persistence.";

    private static final String ENTITY_MANAGER = JPA + "EntityManager";

    private static final List<String> QUERIES = List.of(JPA + "Query", JPA + "TypedQuery");

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public JpaTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Optional<EntityMapping> entity(final JavaType type, final JavaCode code) {
        if (!type.annotated(JPA + "Entity")) {
            return Optional.empty();
        }
        final List<EntityMember> members = new ArrayList<>();
        final List<EntityPart> parts = new ArrayList<>();
        for (final JavaField field : type.instanceFields()) {
            if (field.annotated(JPA + "Transient")) {
                continue;
            }
            final String fieldType = field.type().render();
            if (field.annotated(JPA + "EmbeddedId")) {
                members.add(new EntityMember(field.name(), fieldType, MemberKind.EMBEDDED_KEY, null));
                final String key = field.type().name();
                final JavaType keyType = code.find(key).or(() -> code.describe(key)).orElse(null);
                parts.add(new EmbeddedKey(TypeRef.of(key), simpleName(key), field.name(),
                    keyType == null ? List.of() : keyColumns(keyType)));
                continue;
            }
            final Optional<JavaAnnotation> collection = field.annotation(JPA + "CollectionTable");
            if (field.annotated(JPA + "ElementCollection") && collection.isPresent()) {
                final String table = collection.get().text("name").orElse(field.name()).toLowerCase(Locale.ROOT);
                members.add(new EntityMember(field.name(), fieldType, MemberKind.COLLECTION, table));
                final String joinColumn = collection.get().nested("joinColumns")
                    .flatMap(join -> join.text("name")).orElse(null);
                parts.add(new CollectionTable(table, field.name(), joinColumn, column(field).orElse(field.name()),
                    elementType(field)));
                continue;
            }
            final MemberKind kind = field.annotated(JPA + "Id") ? MemberKind.PRIMARY_KEY : MemberKind.COLUMN;
            members.add(new EntityMember(field.name(), fieldType, kind, column(field).orElse(field.name())));
        }
        return Optional.of(new EntityMapping(tableName(type), queryName(type), members, parts));
    }

    @Override
    public Optional<Access> databaseAccess(final JavaType type, final JavaCode code) {
        return type.annotated(JPA + "Entity", "javax.persistence.Entity") ? Optional.of(ACCESS) : Optional.empty();
    }

    @Override
    public Optional<String> databaseCall(final String owner, final String method) {
        if (ENTITY_MANAGER.equals(owner) && !method.startsWith("get")
            || QUERIES.contains(owner) && "executeUpdate".equals(method)) {
            return Optional.of(ENTITY_MANAGER);
        }
        return Optional.empty();
    }

    private static List<EntityMember> keyColumns(final JavaType key) {
        return key.instanceFields().stream().map(field -> new EntityMember(field.name(), field.type().render(),
            MemberKind.COLUMN, column(field).orElse(field.name()))).toList();
    }

    private static String elementType(final JavaField field) {
        final List<JavaTypeRef> arguments = field.type().arguments();
        return arguments.isEmpty() ? field.type().render() : arguments.getLast().render();
    }

    private static Optional<String> column(final JavaField field) {
        return field.annotation(JPA + "Column").flatMap(column -> column.text("name"))
            .or(() -> field.annotation(JPA + "JoinColumn").flatMap(column -> column.text("name")));
    }

    private static String tableName(final JavaType entity) {
        return entity.annotation(JPA + "Table").flatMap(table -> table.text("name")).orElse(entity.simpleName())
            .toLowerCase(Locale.ROOT);
    }

    private static String queryName(final JavaType entity) {
        return entity.annotation(JPA + "Entity").flatMap(annotation -> annotation.text("name"))
            .orElse(entity.simpleName());
    }

    private static String simpleName(final String binaryName) {
        final String name = binaryName.substring(binaryName.lastIndexOf('.') + 1);
        return name.substring(name.lastIndexOf('$') + 1);
    }

    @Override
    public void hints(final TechnologyHints.Builder hints) {
        hints.library("jakarta.persistence", LibraryGroup.PERSISTENCE)
            .library("javax.persistence", LibraryGroup.PERSISTENCE)
            .library("jakarta.transaction", LibraryGroup.PERSISTENCE)
            .frameworks("javax.persistence.").persistence(JPA, "javax.persistence.")
            .persistenceLibrary(JPA, "jpa").persistenceLibrary("javax.persistence.", "jpa");
    }
}
