package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Builds small type facts for the tests of the profiles; names are relative to {@value #BASE}.
 */
public final class FactsBuilder {

    /** Base package of the test applications. */
    public static final String BASE = "com.example.shop";

    private final Map<TypeRef, Draft> drafts = new LinkedHashMap<>();
    private final Set<TypeRef> codeRoles = new TreeSet<>();

    /**
     * Qualified type of a relative name.
     *
     * @param name relative name, e.g. {@code domain.Order}
     * @return the type
     */
    public static TypeRef ref(final String name) {
        final boolean qualified = name.startsWith(BASE) || List.of("java.", "javax.", "jakarta.", "org.", "picocli.")
            .stream().anyMatch(name::startsWith);
        return TypeRef.of(qualified ? name : BASE + "." + name);
    }

    /**
     * Adds a type.
     *
     * @param name       relative name
     * @param kind       kind
     * @param supertypes relative or qualified names of supertypes
     * @return this builder
     */
    public FactsBuilder type(final String name, final TypeKind kind, final String... supertypes) {
        drafts.put(ref(name), new Draft(ref(name), kind, Arrays.stream(supertypes).map(FactsBuilder::ref).toList()));
        return this;
    }

    /**
     * Adds a field.
     *
     * @param owner relative name of the owner
     * @param name  field name
     * @param type  relative or qualified name of the field type
     * @return this builder
     */
    public FactsBuilder field(final String owner, final String name, final String type) {
        drafts.get(ref(owner)).fields.add(new FieldInfo(name, ref(type), Cardinality.ONE));
        return this;
    }

    /**
     * Adds a field with an annotation without attributes, e.g. a persistence identity.
     *
     * @param owner      owning type
     * @param name       field name
     * @param type       field type
     * @param annotation qualified annotation
     * @return this builder
     */
    public FactsBuilder annotatedField(final String owner, final String name, final String type,
            final String annotation) {
        final java.util.SortedMap<TypeRef, java.util.SortedMap<String, String>> annotations = new TreeMap<>();
        annotations.put(TypeRef.of(annotation), new TreeMap<>());
        drafts.get(ref(owner)).fields.add(new FieldInfo(name, ref(type), Cardinality.ONE, null, annotations));
        return this;
    }

    /**
     * Adds a method.
     *
     * @param owner      relative name of the owner
     * @param name       method name
     * @param returns    relative or qualified name of the return type, e.g. {@code void}
     * @param declared   declared return type with type arguments, {@code null} for the plain type
     * @param parameters relative or qualified names of the parameter types
     * @return this builder
     */
    public FactsBuilder method(final String owner, final String name, final String returns, final String declared,
            final String... parameters) {
        final TypeRef result = "void".equals(returns) ? TypeRef.of("void") : ref(returns);
        drafts.get(ref(owner)).methods.add(new MethodInfo(name, Arrays.stream(parameters).map(FactsBuilder::ref)
            .toList(), result, List.of(), declared));
        return this;
    }

    /**
     * Adds an annotation.
     *
     * @param owner      relative name of the owner
     * @param annotation qualified name of the annotation
     * @return this builder
     */
    public FactsBuilder annotate(final String owner, final String annotation) {
        drafts.get(ref(owner)).annotations.add(TypeRef.of(annotation));
        return this;
    }

    /**
     * Marks a type whose role comes from the code.
     *
     * @param name relative name
     * @return this builder
     */
    public FactsBuilder codeRole(final String name) {
        codeRoles.add(ref(name));
        return this;
    }

    /**
     * Builds the facts.
     *
     * @return the facts
     */
    public TypeFacts build() {
        final TreeMap<TypeRef, TypeInfo> types = new TreeMap<>();
        drafts.values().forEach(draft -> types.put(draft.type, new TypeInfo(draft.type, draft.kind,
            new TreeSet<>(draft.supertypes), null, draft.fields, draft.methods, new TreeSet<>(draft.annotations),
            null)));
        return TypeFacts.of(BASE, types, codeRoles);
    }

    /** A type under construction. */
    private static final class Draft {

        private final TypeRef type;
        private final TypeKind kind;
        private final List<TypeRef> supertypes;
        private final List<FieldInfo> fields = new ArrayList<>();
        private final List<MethodInfo> methods = new ArrayList<>();
        private final List<TypeRef> annotations = new ArrayList<>();

        Draft(final TypeRef type, final TypeKind kind, final List<TypeRef> supertypes) {
            this.type = type;
            this.kind = kind;
            this.supertypes = supertypes;
        }
    }
}
