package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.FieldVisitor;
import net.bytebuddy.jar.asm.Handle;
import net.bytebuddy.jar.asm.Label;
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
        return readWithLines(classFile).calls();
    }

    /**
     * Reads the calls of all methods of a class with the source line of each, if the class file names lines.
     *
     * @param classFile bytes of the class file
     * @return calls per method key ({@code name + descriptor}) and the first line of each call per method key
     */
    static Calls readWithLines(final byte[] classFile) {
        final ClassReader reader = new ClassReader(classFile);
        final String owner = reader.getClassName();
        final Map<String, List<Entry>> raw = new LinkedHashMap<>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                final List<Entry> entries = new ArrayList<>();
                raw.put(name + descriptor, entries);
                return new MethodVisitor(Opcodes.ASM9) {
                    private int line;

                    @Override
                    public void visitLineNumber(final int number, final Label start) {
                        line = number;
                    }

                    @Override
                    public void visitMethodInsn(final int opcode, final String callee, final String method,
                            final String methodDescriptor, final boolean isInterface) {
                        entries.add(new Entry(new CallSite(TypeRef.of(callee.replace('/', '.')), method,
                            parameters(methodDescriptor)), line));
                    }

                    @Override
                    public void visitInvokeDynamicInsn(final String method, final String methodDescriptor,
                            final Handle bootstrap, final Object... arguments) {
                        for (final Object argument : arguments) {
                            // Only method handles are calls; records also pass handles of their fields.
                            if (argument instanceof Handle handle && handle.getDesc().startsWith("(")) {
                                if (handle.getOwner().equals(owner)) {
                                    entries.add(new Entry(handle.getName() + handle.getDesc(), line));
                                } else {
                                    entries.add(new Entry(new CallSite(TypeRef.of(handle.getOwner()
                                        .replace('/', '.')), handle.getName(), parameters(handle.getDesc())),
                                        line));
                                }
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
        final Map<String, List<CallSite>> calls = new HashMap<>();
        final Map<String, Map<CallSite, Integer>> lines = new HashMap<>();
        raw.keySet().forEach(key -> {
            final Set<CallSite> found = new LinkedHashSet<>();
            final Map<CallSite, Integer> at = new HashMap<>();
            collect(key, raw, owner, found, at, new HashSet<>());
            calls.put(key, List.copyOf(found));
            lines.put(key, Map.copyOf(at));
        });
        return new Calls(calls, lines);
    }

    /**
     * The calls of the methods of a class.
     *
     * @param calls calls per method key, in order of appearance without duplicates
     * @param lines first source line of each call per method key; empty for a class file without lines
     */
    record Calls(Map<String, List<CallSite>> calls, Map<String, Map<CallSite, Integer>> lines) {
    }

    /** A call, or the key of a method of the same class it reaches, at a source line ({@code 0} if unknown). */
    private record Entry(Object value, int line) {
    }

    /**
     * The erased parameter types of a method descriptor.
     */
    private static List<TypeRef> parameters(final String descriptor) {
        return Arrays.stream(Type.getArgumentTypes(descriptor))
            .map(type -> TypeRef.of(type.getClassName()))
            .toList();
    }

    private static void collect(final String key, final Map<String, List<Entry>> raw, final String owner,
            final Set<CallSite> calls, final Map<CallSite, Integer> lines, final Set<String> visited) {
        if (!visited.add(key) || !raw.containsKey(key)) {
            return;
        }
        for (final Entry entry : raw.get(key)) {
            if (entry.value() instanceof CallSite call) {
                add(call, entry.line(), calls, lines);
            } else if (entry.value() instanceof String local) {
                if (local.startsWith("lambda$")) {
                    collect(local, raw, owner, calls, lines, visited);
                } else {
                    final String name = local.substring(0, local.indexOf('('));
                    add(new CallSite(TypeRef.of(owner.replace('/', '.')), name,
                        parameters(local.substring(local.indexOf('(')))), entry.line(), calls, lines);
                }
            }
        }
    }

    private static void add(final CallSite call, final int line, final Set<CallSite> calls,
            final Map<CallSite, Integer> lines) {
        calls.add(call);
        if (line > 0) {
            lines.putIfAbsent(call, line);
        }
    }
}
