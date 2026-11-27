package de.kimmlingen.dddlens.adapter.out.bytecode;

import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.FieldVisitor;
import net.bytebuddy.jar.asm.Handle;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

/**
 * Reads the method calls of a class file. Calls inside lambda bodies count as calls of the method that creates the
 * lambda, because the compiler moves lambda bodies into synthetic methods of the same class.
 */
final class CallSiteReader {

    private CallSiteReader() {
    }

    /**
     * Reads the names of the superclass (except {@code Object}) and the interfaces of a class.
     *
     * @param classFile bytes of the class file
     * @return binary names
     */
    static List<String> supertypes(final byte[] classFile) {
        final ClassReader reader = new ClassReader(classFile);
        final List<String> names = new ArrayList<>();
        if (reader.getSuperName() != null && !"java/lang/Object".equals(reader.getSuperName())) {
            names.add(reader.getSuperName().replace('/', '.'));
        }
        for (final String anInterface : reader.getInterfaces()) {
            names.add(anInterface.replace('/', '.'));
        }
        return names;
    }

    /**
     * Reads the descriptors of all fields of a class, without resolving their types.
     *
     * @param classFile bytes of the class file
     * @return descriptor per field name
     */
    static Map<String, String> fieldDescriptors(final byte[] classFile) {
        final Map<String, String> fields = new HashMap<>();
        new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(final int access, final String name,
                    final String descriptor, final String signature, final Object value) {
                fields.put(name, descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return fields;
    }

    /**
     * Reads the calls of all methods of a class.
     *
     * @param classFile bytes of the class file
     * @return calls per method key ({@code name + descriptor}), in order of appearance without duplicates
     */
    static Map<String, List<CallSite>> read(final byte[] classFile) {
        final ClassReader reader = new ClassReader(classFile);
        final String owner = reader.getClassName();
        final Map<String, List<Object>> raw = new LinkedHashMap<>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                final List<Object> entries = new ArrayList<>();
                raw.put(name + descriptor, entries);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(final int opcode, final String callee, final String method,
                            final String methodDescriptor, final boolean isInterface) {
                        entries.add(new CallSite(TypeRef.of(callee.replace('/', '.')), method,
                            parameters(methodDescriptor)));
                    }

                    @Override
                    public void visitInvokeDynamicInsn(final String method, final String methodDescriptor,
                            final Handle bootstrap, final Object... arguments) {
                        for (final Object argument : arguments) {
                            // Only method handles are calls; records also pass handles of their fields.
                            if (argument instanceof Handle handle && handle.getDesc().startsWith("(")) {
                                if (handle.getOwner().equals(owner)) {
                                    entries.add(handle.getName() + handle.getDesc());
                                } else {
                                    entries.add(new CallSite(TypeRef.of(handle.getOwner().replace('/', '.')),
                                        handle.getName(), parameters(handle.getDesc())));
                                }
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        final Map<String, List<CallSite>> result = new HashMap<>();
        raw.keySet().forEach(key -> result.put(key, resolve(key, raw, owner)));
        return result;
    }

    /**
     * The erased parameter types of a method descriptor.
     */
    private static List<TypeRef> parameters(final String descriptor) {
        return Arrays.stream(Type.getArgumentTypes(descriptor))
            .map(type -> TypeRef.of(type.getClassName()))
            .toList();
    }

    private static List<CallSite> resolve(final String key, final Map<String, List<Object>> raw, final String owner) {
        final Set<CallSite> calls = new java.util.LinkedHashSet<>();
        collect(key, raw, owner, calls, new HashSet<>());
        return List.copyOf(calls);
    }

    private static void collect(final String key, final Map<String, List<Object>> raw, final String owner,
            final Set<CallSite> calls, final Set<String> visited) {
        if (!visited.add(key) || !raw.containsKey(key)) {
            return;
        }
        for (final Object entry : raw.get(key)) {
            if (entry instanceof CallSite call) {
                calls.add(call);
            } else if (entry instanceof String local) {
                if (local.startsWith("lambda$")) {
                    collect(local, raw, owner, calls, visited);
                } else {
                    final String name = local.substring(0, local.indexOf('('));
                    calls.add(new CallSite(TypeRef.of(owner.replace('/', '.')), name,
                        parameters(local.substring(local.indexOf('(')))));
                }
            }
        }
    }
}
