package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.Handle;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

/**
 * Reads from the bytecode of a class which methods one of its methods calls, in which order.
 *
 * <p>Calls of own methods of the class (private helpers, lambdas) are inlined, so that the list contains the calls to
 * other classes in source order. Branches and loops are not considered.
 */
final class AdapterCallReader {

    private static final int MAX_INLINE_DEPTH = 4;

    /**
     * Call of a method of another class.
     *
     * @param owner  binary name of the called class (as in the bytecode)
     * @param method name of the method
     */
    record Call(String owner, String method) {
    }

    private AdapterCallReader() {
    }

    /**
     * Returns the calls of a method to other classes.
     *
     * @param classFile      bytes of the class file
     * @param methodName     name of the method
     * @param parameterCount number of parameters, negative for any; with overloads the first matching non-synthetic
     *                       method counts
     * @return calls in source order; empty if the method is missing
     */
    static List<Call> calls(final byte[] classFile, final String methodName, final int parameterCount) {
        return read(classFile, methodName, parameterCount, false);
    }

    /**
     * Returns the own methods of the class a method reaches through its private helpers and lambdas, the method
     * itself excluded; e.g. the helper that actually sends a message.
     *
     * @param classFile      bytes of the class file
     * @param methodName     name of the method
     * @param parameterCount number of parameters, negative for any; with overloads the first matching non-synthetic
     *                       method counts
     * @return the reached own methods as calls of the class itself, in source order; empty if the method is missing
     */
    static List<Call> ownMethods(final byte[] classFile, final String methodName, final int parameterCount) {
        return read(classFile, methodName, parameterCount, true);
    }

    private static List<Call> read(final byte[] classFile, final String methodName, final int parameterCount,
            final boolean own) {
        final Map<String, List<String[]>> methods = new LinkedHashMap<>();
        final Map<String, Integer> access = new LinkedHashMap<>();
        final ClassReader reader = new ClassReader(classFile);
        final String internalName = reader.getClassName();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int flags, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                final List<String[]> events = new ArrayList<>();
                methods.put(name + descriptor, events);
                access.put(name + descriptor, flags);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(final int opcode, final String owner, final String called,
                            final String desc, final boolean isInterface) {
                        events.add(new String[] {owner, called, desc});
                    }

                    @Override
                    public void visitInvokeDynamicInsn(final String called, final String desc, final Handle bootstrap,
                            final Object... arguments) {
                        for (final Object argument : arguments) {
                            if (argument instanceof Handle handle && handle.getOwner().equals(internalName)) {
                                events.add(new String[] {handle.getOwner(), handle.getName(), handle.getDesc()});
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
        String start = null;
        for (final Map.Entry<String, Integer> method : access.entrySet()) {
            final String key = method.getKey();
            final boolean synthetic = (method.getValue() & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0;
            if (!synthetic && key.startsWith(methodName + "(")
                && (parameterCount < 0
                    || Type.getArgumentTypes(key.substring(methodName.length())).length == parameterCount)) {
                start = key;
                break;
            }
        }
        if (start == null) {
            return List.of();
        }
        final List<Call> result = new ArrayList<>();
        expand(internalName, start, methods, result, new HashSet<>(), 0, own);
        return own ? result.stream().distinct().toList() : result;
    }

    private static void expand(final String internalName, final String key, final Map<String, List<String[]>> methods,
            final List<Call> result, final Set<String> visiting, final int depth, final boolean own) {
        if (!visiting.add(key)) {
            return;
        }
        for (final String[] call : methods.getOrDefault(key, List.of())) {
            final String target = call[1] + call[2];
            if (call[0].equals(internalName) && methods.containsKey(target)) {
                if (depth < MAX_INLINE_DEPTH) {
                    if (own) {
                        result.add(new Call(internalName.replace('/', '.'), call[1]));
                    }
                    expand(internalName, target, methods, result, visiting, depth + 1, own);
                }
            } else if (!own && !"<init>".equals(call[1])) {
                result.add(new Call(call[0].replace('/', '.'), call[1]));
            }
        }
        visiting.remove(key);
    }
}
