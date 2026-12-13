package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import java.util.HashMap;
import java.util.Map;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.Label;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;

/**
 * The first source line of each method of a class, read from the line numbers of its class file.
 */
final class MethodLines {

    private MethodLines() {
    }

    /**
     * Reads the first line of each method.
     *
     * @param classFile bytes of the class file
     * @return the lowest line of each method by name and descriptor; a method without lines is missing
     */
    static Map<String, Integer> of(final byte[] classFile) {
        final Map<String, Integer> lines = new HashMap<>();
        try {
            new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                        final String signature, final String[] exceptions) {
                    final String key = name + descriptor;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitLineNumber(final int line, final Label start) {
                            lines.merge(key, line, Math::min);
                        }
                    };
                }
            }, ClassReader.SKIP_FRAMES);
        } catch (final RuntimeException e) {
            return Map.of();
        }
        return lines;
    }
}
