package de.kimmlingen.dddlens.adapter.out.java.sources;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.CodeModel;
import java.lang.classfile.MethodModel;
import java.lang.classfile.constantpool.StringEntry;
import java.lang.classfile.instruction.ConstantInstruction;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Finds methods whose body the Eclipse compiler replaced because it could not compile it: such a body only throws
 * an {@link Error} with the message {@code Unresolved compilation problem}.
 */
final class UncompilableMethods {

    /** Start of the message the compiler puts into a replaced body. */
    static final String MARKER = "Unresolved compilation problem";

    private UncompilableMethods() {
    }

    /**
     * Scans class files.
     *
     * @param classFiles class files
     * @return methods as {@code type#method}, with {@code $} of nested types replaced by {@code .}
     * @throws IOException if a class file cannot be read
     */
    static SortedSet<String> in(final Iterable<Path> classFiles) throws IOException {
        final SortedSet<String> methods = new TreeSet<>();
        for (final Path file : classFiles) {
            final ClassModel model = ClassFile.of().parse(Files.readAllBytes(file));
            final String type = model.thisClass().asInternalName().replace('/', '.').replace('$', '.');
            for (final MethodModel method : model.methods()) {
                if (replaced(method)) {
                    methods.add(type + "#" + method.methodName().stringValue());
                }
            }
        }
        return methods;
    }

    private static boolean replaced(final MethodModel method) {
        return method.code().map(UncompilableMethods::throwsMarker).orElse(false);
    }

    private static boolean throwsMarker(final CodeModel code) {
        return code.elementStream().anyMatch(element -> element instanceof ConstantInstruction.LoadConstantInstruction load
            && load.constantEntry() instanceof StringEntry text && text.stringValue().startsWith(MARKER));
    }
}
