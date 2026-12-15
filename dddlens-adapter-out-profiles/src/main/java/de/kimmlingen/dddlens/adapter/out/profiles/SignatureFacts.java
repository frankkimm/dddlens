package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.domain.analysis.TypeFacts;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Facts the profiles read from fields and method signatures: which interface loads and saves a type, which field
 * holds the identity, which class keeps no state, which annotation marks an inbound interface.
 */
public final class SignatureFacts {


    private static final Pattern IDENTIFIER_PART = Pattern.compile("[\\p{javaJavaIdentifierPart}.$]");

    private final TypeFacts facts;
    private final TechnologyHints hints;

    /**
     * Creates the facts.
     *
     * @param facts the types of the application
     */
    public SignatureFacts(final TypeFacts facts) {
        this(facts, TechnologyHints.NONE);
    }

    /**
     * Creates the facts with what the technologies of the run name: annotations of inbound interfaces and packages
     * of technical frameworks.
     *
     * @param facts the types of the application
     * @param hints what the technologies name
     */
    public SignatureFacts(final TypeFacts facts, final TechnologyHints hints) {
        this.hints = hints == null ? TechnologyHints.NONE : hints;
        this.facts = facts;
    }

    /**
     * The types of the application.
     *
     * @return the facts
     */
    public TypeFacts facts() {
        return facts;
    }

    /**
     * Tells whether a method returns a type, alone, in a collection or in an optional.
     *
     * @param method the method
     * @param type   the type
     * @return {@code true} if the declared return type names the type
     */
    public static boolean returns(final MethodInfo method, final TypeRef type) {
        return method.returnType().equals(type) || names(method.declaredReturnType(), type);
    }

    /**
     * Tells whether a method takes a type as parameter.
     *
     * @param method the method
     * @param type   the type
     * @return {@code true} if a parameter has the type
     */
    public static boolean takes(final MethodInfo method, final TypeRef type) {
        return method.parameterTypes().contains(type);
    }

    /**
     * Tells whether an interface loads and saves a type: one method takes it, one returns it.
     *
     * @param port the interface
     * @param type the type
     * @return {@code true} if both
     */
    public static boolean loadsAndSaves(final TypeInfo port, final TypeRef type) {
        return port.methods().stream().anyMatch(method -> takes(method, type))
            && port.methods().stream().anyMatch(method -> returns(method, type));
    }

    /**
     * Tells whether a type has exactly one method.
     *
     * @param info the type
     * @return {@code true} with one declared method
     */
    public static boolean singleMethod(final TypeInfo info) {
        return info.methods().size() == 1;
    }

    /**
     * The field that holds the identity of a type: a field of one of the identity types, preferably named after the
     * type ({@code orderId} in {@code Order}) or {@code id}.
     *
     * @param info       the type
     * @param identities the identity types
     * @return the field, empty if the type has none
     */
    public static Optional<FieldInfo> identityField(final TypeInfo info, final Collection<TypeRef> identities) {
        final List<FieldInfo> candidates = info.fields().stream()
            .filter(field -> identities.contains(field.type())).toList();
        final String simple = simpleName(info.type());
        final String own = Character.toLowerCase(simple.charAt(0)) + simple.substring(1) + "Id";
        return candidates.stream().filter(field -> field.name().equals(own) || field.name().equals("id"))
            .findFirst().or(() -> candidates.stream().findFirst());
    }

    /**
     * Analysed types that implement or extend a type, directly or through other analysed types.
     *
     * @param type the supertype
     * @return the subtypes, sorted
     */
    public SortedSet<TypeRef> subtypes(final TypeRef type) {
        final SortedSet<TypeRef> result = new TreeSet<>();
        facts.types().keySet().forEach(candidate -> {
            if (facts.allSupertypes(candidate).contains(type)) {
                result.add(candidate);
            }
        });
        return result;
    }

    /**
     * Tells whether a class keeps no state of its own: every field refers to an analysed interface or class (a
     * collaborator), none to a value, a record or a type of the JDK.
     *
     * @param info the class
     * @return {@code true} without such fields
     */
    public boolean stateless(final TypeInfo info) {
        return info.fields().stream().allMatch(field -> {
            final TypeInfo used = facts.info(field.type());
            return used != null && (used.kind() == TypeKind.INTERFACE || used.kind() == TypeKind.CLASS
                || used.kind() == TypeKind.ABSTRACT_CLASS);
        });
    }

    /**
     * Tells whether a type refers to no technical framework (packages the technologies name as frameworks).
     *
     * @param info the type
     * @return {@code true} if annotations, supertypes, fields and signatures name no framework
     */
    public boolean frameworkFree(final TypeInfo info) {
        final SortedSet<TypeRef> used = new TreeSet<>(info.annotations());
        used.addAll(info.supertypes());
        info.fields().stream().map(FieldInfo::type).forEach(used::add);
        info.methods().forEach(method -> {
            used.addAll(method.parameterTypes());
            used.add(method.returnType());
        });
        return used.stream().noneMatch(type -> hints.framework(type.qualifiedName()));
    }

    /**
     * Tells whether a type serves HTTP by an annotation the technologies name for it, itself or on an analysed
     * supertype; other inbound annotations, e.g. of command lines or build plugins, do not count.
     *
     * @param info the type
     * @return {@code true} with such an annotation
     */
    public boolean httpAnnotated(final TypeInfo info) {
        if (info.annotations().stream().anyMatch(annotation -> hints.httpAnnotations().contains(
            annotation.qualifiedName()))) {
            return true;
        }
        return facts.allSupertypes(info.type()).stream().map(facts::info).filter(Objects::nonNull)
            .anyMatch(supertype -> supertype.annotations().stream().anyMatch(annotation ->
                hints.httpAnnotations().contains(annotation.qualifiedName())));
    }

    /**
     * Tells whether a type carries an annotation of an inbound interface, itself or on an analysed supertype.
     *
     * @param info the type
     * @return {@code true} with such an annotation
     */
    public boolean inboundAnnotated(final TypeInfo info) {
        if (info.annotations().stream().anyMatch(annotation -> hints.inboundAnnotations().contains(
            annotation.qualifiedName()))) {
            return true;
        }
        return facts.allSupertypes(info.type()).stream().map(facts::info).filter(java.util.Objects::nonNull)
            .anyMatch(supertype -> supertype.annotations().stream().anyMatch(annotation ->
                hints.inboundAnnotations().contains(annotation.qualifiedName())));
    }

    /**
     * Tells whether a type has a field of one of the given types.
     *
     * @param info  the type
     * @param types the field types looked for
     * @return {@code true} with such a field
     */
    public static boolean hasFieldOf(final TypeInfo info, final Collection<TypeRef> types) {
        return info.fields().stream().anyMatch(field -> types.contains(field.type()));
    }

    /**
     * Simple name of a type without its enclosing types.
     *
     * @param type the type
     * @return the simple name
     */
    public static String simpleName(final TypeRef type) {
        final String simple = type.simpleName();
        return simple.substring(simple.lastIndexOf('.') + 1);
    }

    private static boolean names(final String declared, final TypeRef type) {
        final String name = type.qualifiedName().replace('$', '.');
        final String text = declared.replace('$', '.');
        int index = text.indexOf(name);
        while (index >= 0) {
            final int end = index + name.length();
            final boolean startOk = index == 0 || !IDENTIFIER_PART.matcher(String.valueOf(text.charAt(index - 1)))
                .matches();
            final boolean endOk = end == text.length() || !IDENTIFIER_PART.matcher(String.valueOf(text.charAt(end)))
                .matches();
            if (startOk && endOk) {
                return true;
            }
            index = text.indexOf(name, index + 1);
        }
        return false;
    }
}
