package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.application.error.DddlensException;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.TypeInventoryPort;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import net.bytebuddy.description.annotation.AnnotationDescription;
import net.bytebuddy.description.field.FieldDescription;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDefinition;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.jar.asm.Type;
import net.bytebuddy.pool.TypePool;

/**
 * Reads types from class files with a Byte Buddy {@link TypePool}, without loading any class.
 */
public class ClassFileInventoryAdapter implements TypeInventoryPort {

    /** Name prefix of the synthetic methods through which the Eclipse compiler refers to private methods. */
    private static final String ACCESSOR = "access$";

    /**
     * {@inheritDoc}.
     */
    @Override
    public TypeInventory read(final AnalysisInput input) {
        final Map<String, String> names = ClassFiles.list(input.analysisEntries());
        final List<TypeInfo> infos = new ArrayList<>();
        try (ClassFileLocator locator = ClassFiles.locator(input)) {
            final TypePool pool = TypePool.Default.of(locator);
            final Map<String, ClassFileFacts> facts = new LinkedHashMap<>();
            // the classes are read here; the progress names each one before it is read
            final WorkProgress progress = WorkProgress.current();
            int done = 0;
            for (final String name : names.keySet()) {
                progress.worked(done++, names.size(), simpleName(name));
                facts.put(name, facts(locator, name));
            }
            progress.worked(names.size(), names.size(), null);
            final Map<String, List<CallSite>> accessors = accessors(facts);
            names.forEach((name, origin) -> {
                final TypePool.Resolution resolution = pool.describe(name);
                if (resolution.isResolved()) {
                    infos.add(toTypeInfo(resolution.resolve(), origin, facts.get(name).through(accessors)));
                }
            });
        } catch (final IOException e) {
            throw new DddlensException(DddlensException.UNREADABLE_CLASSES, e.getMessage(), e);
        }
        return TypeInventory.of(infos);
    }

    /** The name of a class without its package, as the progress shows it. */
    private static String simpleName(final String binaryName) {
        return binaryName.substring(binaryName.lastIndexOf('.') + 1);
    }

    /**
     * The synthetic access methods of all classes with the calls they make, by {@code owner#name}. For a method
     * reference to a private method of a nested class the Eclipse compiler refers to such a method
     * ({@code access$0}); javac refers to the method itself.
     *
     * @param facts the facts per binary name
     * @return the calls per access method
     */
    static Map<String, List<CallSite>> accessors(final Map<String, ClassFileFacts> facts) {
        final Map<String, List<CallSite>> accessors = new HashMap<>();
        facts.forEach((name, fact) -> fact.calls().forEach((key, calls) -> {
            if (key.startsWith(ACCESSOR)) {
                accessors.put(name + "#" + key.substring(0, key.indexOf('(')), calls);
            }
        }));
        return accessors;
    }

    /**
     * Converts a type description.
     *
     * @param type   the type
     * @param origin entry the type comes from
     * @param facts  calls per method and field descriptors read from the class file
     * @return the type information
     */
    static TypeInfo toTypeInfo(final TypeDescription type, final String origin,
            final ClassFileFacts facts) {
        final Map<String, List<CallSite>> calls = facts.calls();
        final SortedSet<TypeRef> supertypes = new TreeSet<>();
        final SortedMap<TypeRef, List<TypeRef>> arguments = new TreeMap<>();
        try {
            final List<TypeDescription.Generic> generics = new ArrayList<>();
            safe(type::getSuperClass).filter(superClass -> !isObject(superClass)).ifPresent(generics::add);
            safe(type::getInterfaces).ifPresent(interfaces -> interfaces.forEach(generics::add));
            for (final TypeDescription.Generic generic : generics) {
                final TypeRef erasure = ref(generic);
                supertypes.add(erasure);
                if (generic.getSort() == TypeDefinition.Sort.PARAMETERIZED) {
                    arguments.put(erasure, generic.getTypeArguments().stream().map(ClassFileInventoryAdapter::ref)
                        .toList());
                }
            }
        } catch (final RuntimeException e) {
            // A supertype is not on the class path: take the names from the class file, without type arguments.
            supertypes.clear();
            arguments.clear();
            facts.supertypes().forEach(name -> supertypes.add(TypeRef.of(name)));
        }
        final List<FieldInfo> fields = type.getDeclaredFields().stream()
            .filter(field -> !field.isStatic() && !field.isSynthetic())
            .map(field -> safeField(field, facts.fieldDescriptors()))
            .toList();
        final List<MethodInfo> methods = type.getDeclaredMethods().stream()
            .filter(MethodDescription::isMethod)
            .filter(method -> !method.isSynthetic() && !method.isBridge())
            .map(method -> toMethod(method, calls, facts.lines()))
            .toList();
        final SortedSet<TypeRef> annotations = new TreeSet<>();
        for (final AnnotationDescription annotation : type.getDeclaredAnnotations()) {
            safe(annotation::getAnnotationType).ifPresent(annotationType ->
                annotations.add(TypeRef.of(annotationType.getName())));
        }
        final List<String> enumConstants = type.isEnum() ? type.getDeclaredFields().stream()
            .filter(FieldDescription::isEnum).map(FieldDescription::getName).toList() : List.of();
        return new TypeInfo(TypeRef.of(type.getName()), kind(type), supertypes, arguments, fields, methods,
            annotations, origin, enumConstants);
    }

    /**
     * Facts read directly from a class file, independent of the class path.
     *
     * @param calls            calls per method key ({@code name + descriptor})
     * @param fieldDescriptors descriptor per field name
     * @param supertypes       binary names of the superclass (except {@code Object}) and the interfaces
     * @param lines            first source line of each call per method key; empty without lines
     */
    record ClassFileFacts(Map<String, List<CallSite>> calls, Map<String, String> fieldDescriptors,
            List<String> supertypes, Map<String, Map<CallSite, Integer>> lines) {

        /**
         * Creates facts without lines of the calls.
         *
         * @param calls            calls per method key
         * @param fieldDescriptors descriptor per field name
         * @param supertypes       names of the supertypes
         */
        ClassFileFacts(final Map<String, List<CallSite>> calls, final Map<String, String> fieldDescriptors,
                final List<String> supertypes) {
            this(calls, fieldDescriptors, supertypes, Map.of());
        }

        /**
         * Replaces each call of a synthetic access method by the calls the access method makes, as javac calls the
         * member directly.
         *
         * @param accessors calls per access method, by {@code owner#name}
         * @return the facts with the calls replaced
         */
        ClassFileFacts through(final Map<String, List<CallSite>> accessors) {
            if (accessors.isEmpty()) {
                return this;
            }
            final Map<String, List<CallSite>> replaced = new LinkedHashMap<>();
            calls.forEach((key, sites) -> {
                final Set<CallSite> result = new LinkedHashSet<>();
                for (final CallSite site : sites) {
                    final List<CallSite> through = site.method().startsWith(ACCESSOR)
                        ? accessors.get(site.owner().qualifiedName() + "#" + site.method()) : null;
                    if (through == null) {
                        result.add(site);
                    } else {
                        result.addAll(through);
                    }
                }
                replaced.put(key, List.copyOf(result));
            });
            return new ClassFileFacts(replaced, fieldDescriptors, supertypes, lines);
        }
    }

    private static ClassFileFacts facts(final ClassFileLocator locator, final String name) {
        try {
            final ClassFileLocator.Resolution resolution = locator.locate(name);
            if (!resolution.isResolved()) {
                return new ClassFileFacts(Map.of(), Map.of(), List.of());
            }
            final byte[] classFile = resolution.resolve();
            final CallSiteReader.Calls calls = CallSiteReader.readWithLines(classFile);
            return new ClassFileFacts(calls.calls(), CallSiteReader.fieldDescriptors(classFile),
                CallSiteReader.supertypes(classFile), calls.lines());
        } catch (final IOException | RuntimeException e) {
            return new ClassFileFacts(Map.of(), Map.of(), List.of());
        }
    }

    /**
     * Converts a method. If a parameter or return type is not on the class path, the erasures come from the
     * descriptor in the class file; with overloads of such a method the first one counts.
     */
    private static MethodInfo toMethod(final MethodDescription method, final Map<String, List<CallSite>> calls,
            final Map<String, Map<CallSite, Integer>> lines) {
        try {
            final String key = method.getInternalName() + method.getDescriptor();
            return new MethodInfo(method.getName(),
                method.getParameters().asTypeList().stream().map(ClassFileInventoryAdapter::ref).toList(),
                ref(method.getReturnType()), calls.getOrDefault(key, List.of()), typeName(method.getReturnType()),
                method.isPublic(), lines.get(key));
        } catch (final RuntimeException e) {
            final String key = calls.keySet().stream().filter(name -> name.startsWith(method.getName() + "("))
                .sorted().findFirst().orElse(method.getName() + "()Ljava/lang/Object;");
            final String descriptor = key.substring(key.indexOf('('));
            final String returnType = Type.getReturnType(descriptor).getClassName();
            return new MethodInfo(method.getName(), Arrays.stream(Type.getArgumentTypes(descriptor))
                .map(argument -> TypeRef.of(argument.getClassName())).toList(), TypeRef.of(returnType),
                calls.getOrDefault(key, List.of()), returnType, method.isPublic(), lines.get(key));
        }
    }

    /**
     * Converts a field. If its type is not on the class path, the erasure comes from the descriptor in the class
     * file.
     */
    private static FieldInfo safeField(final FieldDescription.InDefinedShape field,
            final Map<String, String> descriptors) {
        FieldInfo result;
        try {
            result = toField(field);
        } catch (final RuntimeException e) {
            final String type = Type.getType(descriptors.getOrDefault(field.getName(), "Ljava/lang/Object;"))
                .getClassName();
            result = new FieldInfo(field.getName(), TypeRef.of(type), Cardinality.ONE, type);
        }
        return result.withAnnotations(fieldAnnotations(field));
    }

    /**
     * Annotations of a field with the values of their attributes as text. Without the annotation on the class path
     * only its name is known.
     */
    private static SortedMap<TypeRef, SortedMap<String, String>> fieldAnnotations(final FieldDescription field) {
        final SortedMap<TypeRef, SortedMap<String, String>> result = new TreeMap<>();
        final List<AnnotationDescription> annotations;
        try {
            annotations = field.getDeclaredAnnotations();
        } catch (final RuntimeException e) {
            return result;
        }
        for (final AnnotationDescription annotation : annotations) {
            safe(annotation::getAnnotationType).ifPresent(annotationType -> {
                final SortedMap<String, String> attributes = new TreeMap<>();
                try {
                    for (final MethodDescription.InDefinedShape attribute : annotationType.getDeclaredMethods()) {
                        attributes.put(attribute.getName(), text(annotation.getValue(attribute).resolve()));
                    }
                } catch (final RuntimeException e) {
                    attributes.clear();
                }
                result.put(TypeRef.of(annotationType.getName()), attributes);
            });
        }
        return result;
    }

    private static String text(final Object value) {
        if (value instanceof Object[] array) {
            return String.join(",", Arrays.stream(array).map(ClassFileInventoryAdapter::text).toList());
        }
        if (value instanceof net.bytebuddy.description.enumeration.EnumerationDescription enumeration) {
            return enumeration.getValue();
        }
        if (value instanceof TypeDescription type) {
            return type.getName();
        }
        return String.valueOf(value);
    }

    private static FieldInfo toField(final FieldDescription.InDefinedShape field) {
        final TypeDescription.Generic type = field.getType();
        final String declared = typeName(type);
        if (type.isArray()) {
            return new FieldInfo(field.getName(), ref(type.getComponentType()), Cardinality.MANY, declared);
        }
        final TypeDescription erasure = type.asErasure();
        if (type.getSort() == TypeDefinition.Sort.PARAMETERIZED) {
            final List<TypeDescription.Generic> arguments = type.getTypeArguments();
            if (isAssignable(erasure, java.util.Map.class) && arguments.size() == 2) {
                return new FieldInfo(field.getName(), ref(arguments.get(1)), Cardinality.MANY, declared);
            }
            if (isAssignable(erasure, Iterable.class) && arguments.size() == 1) {
                return new FieldInfo(field.getName(), ref(arguments.getFirst()), Cardinality.MANY, declared);
            }
            if (erasure.represents(Optional.class) && arguments.size() == 1) {
                return new FieldInfo(field.getName(), ref(arguments.getFirst()), Cardinality.OPTIONAL, declared);
            }
        }
        return new FieldInfo(field.getName(), ref(type), Cardinality.ONE, declared);
    }

    private static String typeName(final TypeDescription.Generic type) {
        try {
            return type.getTypeName();
        } catch (final RuntimeException e) {
            return erasureName(type);
        }
    }

    private static boolean isAssignable(final TypeDescription type, final Class<?> target) {
        try {
            return type.isAssignableTo(target);
        } catch (final RuntimeException e) {
            return false;
        }
    }

    private static TypeKind kind(final TypeDescription type) {
        if (type.isAnnotation()) {
            return TypeKind.ANNOTATION;
        }
        if (type.isInterface()) {
            return TypeKind.INTERFACE;
        }
        if (type.isEnum()) {
            return TypeKind.ENUM;
        }
        if (type.isRecord()) {
            return TypeKind.RECORD;
        }
        return type.isAbstract() ? TypeKind.ABSTRACT_CLASS : TypeKind.CLASS;
    }

    static TypeRef ref(final TypeDefinition type) {
        return TypeRef.of(erasureName(type));
    }

    private static String erasureName(final TypeDefinition type) {
        return switch (type.getSort()) {
            case WILDCARD -> {
                final var generic = (TypeDescription.Generic) type;
                yield generic.getLowerBounds().isEmpty() ? erasureName(generic.getUpperBounds().getOnly())
                    : erasureName(generic.getLowerBounds().getOnly());
            }
            case VARIABLE, VARIABLE_SYMBOLIC -> {
                final var generic = (TypeDescription.Generic) type;
                yield generic.getUpperBounds().isEmpty() ? Object.class.getName()
                    : erasureName(generic.getUpperBounds().getOnly());
            }
            default -> type.asErasure().getName();
        };
    }

    private static boolean isObject(final TypeDescription.Generic type) {
        return type.asErasure().represents(Object.class) || type.asErasure().represents(Record.class)
            || type.asErasure().represents(Enum.class);
    }

    private static <T> Optional<T> safe(final java.util.function.Supplier<T> supplier) {
        try {
            return Optional.ofNullable(supplier.get());
        } catch (final RuntimeException e) {
            return Optional.empty();
        }
    }
}
