package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaParameter;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTypeRef;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.annotation.AnnotationSource;
import net.bytebuddy.description.enumeration.EnumerationDescription;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.type.TypeDefinition;
import net.bytebuddy.description.type.TypeDescription;

/**
 * The types of the Java API over Byte Buddy descriptions. Everything that cannot be read because a type is missing
 * from the class path is left out here, once for all technologies.
 */
final class BytecodeModel {

    private BytecodeModel() {
    }

    /**
     * Wraps a type.
     *
     * @param type the description
     * @param code own types and class path, for the instance fields of own superclasses
     * @return the type of the API
     */
    static JavaType type(final TypeDescription type, final CodeTypes code) {
        return new Type(type, code);
    }

    /**
     * Unwraps a type of the API made here.
     *
     * @param type the type
     * @return the description
     */
    static TypeDescription description(final JavaType type) {
        return ((Type) type).description;
    }

    /**
     * Unwraps a field of the API made here.
     *
     * @param field the field
     * @return the description; empty for a field made elsewhere
     */
    static Optional<FieldDescription> description(final JavaField field) {
        return field instanceof Field made ? Optional.of(made.description) : Optional.empty();
    }

    /**
     * Wraps a method.
     *
     * @param method the description
     * @return the method of the API
     */
    static JavaMethod method(final MethodDescription method) {
        return new Method(method);
    }

    /**
     * Wraps a parameter.
     *
     * @param parameter the description
     * @return the parameter of the API
     */
    static JavaParameter parameter(final ParameterDescription parameter) {
        return new Parameter(parameter);
    }

    /**
     * Wraps a generic type.
     *
     * @param type the description
     * @return the type reference
     */
    static JavaTypeRef ref(final TypeDefinition type) {
        return new Ref(type);
    }

    /**
     * Unwraps a type reference made here.
     *
     * @param ref the reference
     * @return the description
     */
    static TypeDefinition definition(final JavaTypeRef ref) {
        return ((Ref) ref).definition;
    }

    private static <T> T safely(final Supplier<T> read, final T fallback) {
        try {
            return read.get();
        } catch (final IllegalStateException | IllegalArgumentException e) {
            return fallback;
        }
    }

    private static List<JavaAnnotation> annotations(final AnnotationSource source) {
        return safely(() -> source.getDeclaredAnnotations().stream().map(Annotation::new)
            .map(JavaAnnotation.class::cast).toList(), List.of());
    }

    private record Type(TypeDescription description, CodeTypes code) implements JavaType {

        @Override
        public String name() {
            return description.getName();
        }

        @Override
        public String simpleName() {
            return description.getSimpleName();
        }

        @Override
        public String packageName() {
            return AdapterTypes.packageName(description);
        }

        @Override
        public boolean isInterface() {
            return safely(description::isInterface, false);
        }

        @Override
        public boolean isAbstract() {
            return safely(description::isAbstract, false);
        }

        @Override
        public boolean isAnnotation() {
            return safely(description::isAnnotation, false);
        }

        @Override
        public boolean isEnum() {
            return safely(description::isEnum, false);
        }

        @Override
        public boolean isRecord() {
            return safely(description::isRecord, false);
        }

        @Override
        public List<JavaAnnotation> annotations() {
            return BytecodeModel.annotations(description);
        }

        @Override
        public List<JavaMethod> methods() {
            final Map<String, Integer> lines = lines();
            return safely(() -> description.getDeclaredMethods().stream()
                .filter(method -> method.isMethod() && !method.isSynthetic() && !method.isBridge())
                .map(method -> (JavaMethod) new Method(method, lines)).toList(), List.of());
        }

        /** The first lines of the methods, read from the class file. */
        private Map<String, Integer> lines() {
            return safely(() -> code.classFile(description.getName()).map(MethodLines::of).orElse(Map.of()),
                Map.of());
        }

        @Override
        public List<JavaField> instanceFields() {
            return safely(() -> code.instanceFields(description).stream().map(field -> (JavaField) new Field(field))
                .toList(), List.of());
        }

        @Override
        public List<JavaField> staticFields() {
            return safely(() -> description.getDeclaredFields().stream().filter(FieldDescription::isStatic)
                .map(field -> (JavaField) new Field(field)).toList(), List.of());
        }

        @Override
        public List<JavaTypeRef> interfaces() {
            return safely(() -> description.getInterfaces().stream().map(type -> (JavaTypeRef) new Ref(type))
                .toList(), List.of());
        }

        @Override
        public Optional<JavaTypeRef> superclass() {
            return safely(() -> Optional.ofNullable(description.getSuperClass())
                .filter(type -> !type.asErasure().represents(Object.class)).map(type -> (JavaTypeRef) new Ref(type)),
                Optional.empty());
        }
    }

    private record Ref(TypeDefinition definition) implements JavaTypeRef {

        @Override
        public String name() {
            return safely(() -> definition.asErasure().getName(), definition.getTypeName());
        }

        @Override
        public List<JavaTypeRef> arguments() {
            return safely(() -> {
                final TypeDescription.Generic generic = definition.asGenericType();
                return generic.getSort() == TypeDefinition.Sort.PARAMETERIZED
                    ? generic.getTypeArguments().stream().map(argument -> (JavaTypeRef) new Ref(argument)).toList()
                    : List.<JavaTypeRef>of();
            }, List.of());
        }

        @Override
        public String render() {
            return AdapterTypes.render(definition);
        }

        @Override
        public boolean basic() {
            return AdapterTypes.basic(definition);
        }
    }

    private record Method(MethodDescription description, Map<String, Integer> lines) implements JavaMethod {

        Method(final MethodDescription description) {
            this(description, Map.of());
        }

        @Override
        public int line() {
            try {
                return lines.getOrDefault(description.getInternalName() + description.asDefined().getDescriptor(), 0);
            } catch (final IllegalStateException e) {
                return 0;
            }
        }

        @Override
        public String name() {
            return description.getName();
        }

        @Override
        public List<JavaParameter> parameters() {
            return safely(() -> description.getParameters().stream()
                .map(parameter -> (JavaParameter) new Parameter(parameter)).toList(), List.of());
        }

        @Override
        public JavaTypeRef returnType() {
            return new Ref(description.getReturnType());
        }

        @Override
        public boolean isPublic() {
            return description.isPublic();
        }

        @Override
        public boolean isStatic() {
            return description.isStatic();
        }

        @Override
        public boolean isPrivate() {
            return description.isPrivate();
        }

        @Override
        public String signature() {
            try {
                return description.getName() + description.asDefined().getDescriptor().replaceAll("\\).*", ")");
            } catch (final IllegalStateException e) {
                return description.getName() + "/" + description.getParameters().size();
            }
        }

        @Override
        public List<JavaAnnotation> annotations() {
            return BytecodeModel.annotations(description);
        }
    }

    private record Parameter(ParameterDescription description) implements JavaParameter {

        @Override
        public String name() {
            return description.isNamed() ? description.getName() : null;
        }

        @Override
        public JavaTypeRef type() {
            return new Ref(description.getType());
        }

        @Override
        public List<JavaAnnotation> annotations() {
            return BytecodeModel.annotations(description);
        }
    }

    private record Field(FieldDescription description) implements JavaField {

        @Override
        public String name() {
            return description.getName();
        }

        @Override
        public JavaTypeRef type() {
            return new Ref(description.getType());
        }

        @Override
        public boolean isStatic() {
            return description.isStatic();
        }

        @Override
        public List<JavaAnnotation> annotations() {
            return BytecodeModel.annotations(description);
        }
    }

    private record Annotation(AnnotationDescription description) implements JavaAnnotation {

        @Override
        public String name() {
            return description.getAnnotationType().getName();
        }

        @Override
        public Optional<String> text(final String property) {
            return AdapterTypes.text(description, property);
        }

        @Override
        public List<String> texts(final String property) {
            return safely(() -> {
                final Object value = description.getValue(property).resolve();
                if (value instanceof String text) {
                    return text.isBlank() ? List.<String>of() : List.of(text.strip());
                }
                if (value instanceof String[] array) {
                    return Arrays.stream(array).filter(text -> !text.isBlank()).map(String::strip).toList();
                }
                return List.<String>of();
            }, List.of());
        }

        @Override
        public List<String> enumerations(final String property) {
            return safely(() -> {
                final Object value = description.getValue(property).resolve();
                if (value instanceof EnumerationDescription[] array) {
                    return Arrays.stream(array).map(EnumerationDescription::getValue).toList();
                }
                if (value instanceof EnumerationDescription single) {
                    return List.of(single.getValue());
                }
                return List.<String>of();
            }, List.of());
        }

        @Override
        public List<String> types(final String property) {
            return AdapterTypes.types(description, property).stream().map(TypeDescription::getName).toList();
        }

        @Override
        public Optional<JavaAnnotation> nested(final String property) {
            return AdapterTypes.nested(description, property).map(Annotation::new);
        }

        @Override
        public List<JavaAnnotation> nestedList(final String property) {
            return safely(() -> {
                final Object value = description.getValue(property).resolve();
                if (value instanceof AnnotationDescription[] array) {
                    return Arrays.stream(array).map(item -> (JavaAnnotation) new Annotation(item)).toList();
                }
                if (value instanceof AnnotationDescription single) {
                    return List.<JavaAnnotation>of(new Annotation(single));
                }
                return List.<JavaAnnotation>of();
            }, List.of());
        }

        @Override
        public List<JavaAnnotation> metaAnnotations() {
            return BytecodeModel.annotations(description.getAnnotationType());
        }
    }
}
