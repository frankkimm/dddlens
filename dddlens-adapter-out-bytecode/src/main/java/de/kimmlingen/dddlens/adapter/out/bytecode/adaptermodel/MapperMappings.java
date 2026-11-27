package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.method.ParameterDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.pool.TypePool;

/**
 * Determines from the method signatures of MapStruct mappers which own type is mapped to which.
 *
 * <p>The target of a method is its return type, for {@code void} methods the parameter annotated with
 * {@code @MappingTarget}; all other parameters are sources. Collections and {@code Optional} are reduced to their
 * element types. Mappers that a mapper includes via {@code @Mapper(uses = …)} count as well.
 */
final class MapperMappings {

    private static final String MAPPER = "org.mapstruct.Mapper";

    private static final String MAPPING_TARGET = "org.mapstruct.MappingTarget";

    private final AdapterTypes types;

    /**
     * Mapping of a source type to a target type by a mapper.
     *
     * @param source source type
     * @param target target type
     * @param mapper simple name of the mapper
     */
    record Mapping(TypeDescription source, TypeDescription target, String mapper) {
    }

    /**
     * Creates the evaluation.
     *
     * @param types type helpers
     */
    MapperMappings(final AdapterTypes types) {
        this.types = types;
    }

    /**
     * Checks whether a type is a MapStruct mapper.
     *
     * @param type the type
     * @return {@code true} for {@code @Mapper} or an own interface or abstract class named {@code *Mapper}
     */
    boolean mapper(final TypeDescription type) {
        return types.own(type) && (AdapterTypes.annotation(type, MAPPER).isPresent()
            || type.getSimpleName().endsWith("Mapper") && (type.isInterface() || type.isAbstract()));
    }

    /**
     * Returns the mappings of a set of mappers including the mappers they use.
     *
     * @param mappers the mappers
     * @return mappings without duplicates
     */
    List<Mapping> mappings(final Iterable<TypeDescription> mappers) {
        final Map<String, TypeDescription> all = new LinkedHashMap<>();
        final Deque<TypeDescription> open = new ArrayDeque<>();
        mappers.forEach(open::add);
        while (!open.isEmpty()) {
            final TypeDescription mapper = open.pop();
            if (all.putIfAbsent(mapper.getName(), mapper) != null) {
                continue;
            }
            AdapterTypes.annotation(mapper, MAPPER).ifPresent(annotation -> AdapterTypes.types(annotation, "uses")
                .stream().filter(types::own).forEach(open::add));
        }
        final Set<Mapping> result = new LinkedHashSet<>();
        for (final TypeDescription mapper : all.values()) {
            for (final MethodDescription method : methods(mapper)) {
                addMappings(mapper, method, result);
            }
        }
        return new ArrayList<>(result);
    }

    /**
     * Returns the own mappers a mapper delegates to.
     *
     * @param mapper the mapper
     * @return the mappers named by the mapper, in declaration order
     */
    List<TypeDescription> uses(final TypeDescription mapper) {
        return AdapterTypes.annotation(mapper, MAPPER)
            .map(annotation -> AdapterTypes.types(annotation, "uses").stream().filter(types::own).toList())
            .orElse(List.of());
    }

    /**
     * Returns the mappings of the methods of one mapper, without the mappers it delegates to.
     *
     * @param mapper the mapper
     * @return the mappings in declaration order, each once
     */
    List<Mapping> ownMappings(final TypeDescription mapper) {
        final Set<Mapping> result = new LinkedHashSet<>();
        for (final MethodDescription method : methods(mapper)) {
            try {
                addMappings(mapper, method, result);
            } catch (final TypePool.Resolution.NoSuchTypeException e) {
                // a type of the signature is missing, e.g. a model generated during the build: no mapping from it
            }
        }
        return new ArrayList<>(result);
    }

    private List<MethodDescription> methods(final TypeDescription mapper) {
        final List<MethodDescription> methods = new ArrayList<>(mapper.getDeclaredMethods());
        for (final String supertype : types.code().allSupertypes(mapper)) {
            types.code().find(supertype).ifPresent(type -> methods.addAll(type.getDeclaredMethods()));
        }
        return methods.stream()
            .filter(method -> method.isMethod() && !method.isStatic() && !method.isPrivate() && !method.isSynthetic()
                && !method.isBridge())
            .toList();
    }

    private void addMappings(final TypeDescription mapper, final MethodDescription method,
            final Set<Mapping> result) {
        final List<TypeDescription> targets = new ArrayList<>();
        final List<ParameterDescription> sources = new ArrayList<>();
        for (final ParameterDescription parameter : method.getParameters()) {
            if (AdapterTypes.annotation(parameter, MAPPING_TARGET).isPresent()) {
                targets.addAll(types.ownTypes(parameter.getType()));
            } else {
                sources.add(parameter);
            }
        }
        if (!method.getReturnType().represents(void.class)) {
            targets.addAll(types.ownTypes(method.getReturnType()));
        }
        for (final ParameterDescription source : sources) {
            for (final TypeDescription sourceType : types.ownTypes(source.getType())) {
                for (final TypeDescription target : targets) {
                    if (!sourceType.getName().equals(target.getName())) {
                        result.add(new Mapping(sourceType, target, mapper.getSimpleName()));
                    }
                }
            }
        }
    }
}
