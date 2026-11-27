package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.FieldVisitor;
import net.bytebuddy.jar.asm.Handle;
import net.bytebuddy.jar.asm.Label;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.jar.asm.Type;

/**
 * Reads the calls of a class to other types together with the values of their arguments, as far as they are
 * constant: string constants, {@code static final} string fields, string concatenations with a constant beginning
 * and fields of the class (whose annotations may name a resource). Everything else is unknown.
 *
 * <p>The operand stack is followed straight through each method; branches are not merged. That is enough for the
 * usual form of a call whose arguments are written in place, and never executes any code.
 */
final class CallSites {

    /**
     * Value of an argument or receiver.
     *
     * @param text  constant text, or for a concatenation its constant beginning; {@code null} if unknown
     * @param field field the value was read from as {@code owner.name} (internal owner name), or {@code null}
     */
    record Value(String text, String field) {

        private static final Value UNKNOWN = new Value(null, null);

        /**
         * Whether the value is a known text.
         *
         * @return {@code true} with text
         */
        boolean constant() {
            return text != null;
        }
    }

    /**
     * Call of a method of another type.
     *
     * @param method    name of the calling method
     * @param owner     internal name of the called type, as in the bytecode
     * @param name      name of the called method
     * @param arguments values of the arguments in order
     * @param receiver  value of the receiver, {@link Value#UNKNOWN} for static calls
     */
    record Site(String method, String owner, String name, List<Value> arguments, Value receiver) {
    }

    private CallSites() {
    }

    /**
     * Reads the calls of a class.
     *
     * @param classFile bytes of the class file
     * @param constants finds the value of a {@code static final} string field, given as {@code owner.name}
     * @return calls in order of the methods and of their position
     */
    static List<Site> read(final byte[] classFile, final Function<String, Optional<String>> constants) {
        final List<Site> sites = new ArrayList<>();
        new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                if ((access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0 && !name.startsWith("lambda$")) {
                    return null;
                }
                return new StackVisitor(enclosing(name), constants, sites);
            }
        }, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        return sites;
    }

    /**
     * Reads the {@code static final} string constants a class declares: from the constant value of the field or
     * from a constant stored in it by the static initializer.
     *
     * @param classFile bytes of the class file
     * @return constants by field name
     */
    static Map<String, String> constants(final byte[] classFile) {
        final Map<String, String> result = new HashMap<>();
        final ClassReader reader = new ClassReader(classFile);
        final String self = reader.getClassName();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(final int access, final String name, final String descriptor,
                    final String signature, final Object value) {
                if (value instanceof String text && (access & Opcodes.ACC_STATIC) != 0) {
                    result.put(name, text);
                }
                return null;
            }

            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                if (!"<clinit>".equals(name)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM9) {
                    private String last;

                    @Override
                    public void visitLdcInsn(final Object value) {
                        last = value instanceof String text ? text : null;
                    }

                    @Override
                    public void visitFieldInsn(final int opcode, final String owner, final String field,
                            final String fieldDescriptor) {
                        if (opcode == Opcodes.PUTSTATIC && owner.equals(self) && last != null) {
                            result.putIfAbsent(field, last);
                        }
                        last = null;
                    }

                    @Override
                    public void visitMethodInsn(final int opcode, final String owner, final String method,
                            final String methodDescriptor, final boolean isInterface) {
                        last = null;
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
        return result;
    }

    /**
     * Name of the method a lambda body belongs to: {@code lambda$send$0} belongs to {@code send}.
     */
    private static String enclosing(final String name) {
        if (name.startsWith("lambda$")) {
            final int end = name.indexOf('$', "lambda$".length());
            return end < 0 ? name : name.substring("lambda$".length(), end);
        }
        return name;
    }

    /**
     * Follows the operand stack of one method.
     */
    private static final class StackVisitor extends MethodVisitor {

        private final String method;
        private final Function<String, Optional<String>> constants;
        private final List<Site> sites;
        private final Deque<Value> stack = new ArrayDeque<>();

        StackVisitor(final String method, final Function<String, Optional<String>> constants,
                final List<Site> sites) {
            super(Opcodes.ASM9);
            this.method = method;
            this.constants = constants;
            this.sites = sites;
        }

        private void push(final Value value) {
            stack.push(value);
        }

        private Value pop() {
            return stack.isEmpty() ? Value.UNKNOWN : stack.pop();
        }

        private void pop(final int count) {
            for (int i = 0; i < count; i++) {
                pop();
            }
        }

        @Override
        public void visitInsn(final int opcode) {
            if (opcode == Opcodes.ACONST_NULL || opcode >= Opcodes.ICONST_M1 && opcode <= Opcodes.DCONST_1) {
                push(Value.UNKNOWN);
            } else if (opcode >= Opcodes.IALOAD && opcode <= Opcodes.SALOAD) {
                pop(2);
                push(Value.UNKNOWN);
            } else if (opcode >= Opcodes.IASTORE && opcode <= Opcodes.SASTORE) {
                pop(3);
            } else if (opcode == Opcodes.POP || opcode == Opcodes.POP2 || opcode == Opcodes.MONITORENTER
                || opcode == Opcodes.MONITOREXIT) {
                pop();
            } else if (opcode >= Opcodes.DUP && opcode <= Opcodes.DUP2_X2) {
                final Value top = pop();
                push(top);
                push(top);
            } else if (opcode == Opcodes.SWAP) {
                final Value first = pop();
                final Value second = pop();
                push(first);
                push(second);
            } else if (opcode >= Opcodes.IADD && opcode <= Opcodes.DREM || opcode >= Opcodes.ISHL
                && opcode <= Opcodes.LXOR || opcode >= Opcodes.LCMP && opcode <= Opcodes.DCMPG) {
                pop(2);
                push(Value.UNKNOWN);
            } else if (opcode >= Opcodes.INEG && opcode <= Opcodes.DNEG || opcode >= Opcodes.I2L
                && opcode <= Opcodes.I2S || opcode == Opcodes.ARRAYLENGTH) {
                pop();
                push(Value.UNKNOWN);
            } else if (opcode >= Opcodes.IRETURN && opcode <= Opcodes.RETURN || opcode == Opcodes.ATHROW) {
                stack.clear();
            }
        }

        @Override
        public void visitIntInsn(final int opcode, final int operand) {
            if (opcode == Opcodes.NEWARRAY) {
                pop();
            }
            push(Value.UNKNOWN);
        }

        @Override
        public void visitVarInsn(final int opcode, final int index) {
            if (opcode >= Opcodes.ILOAD && opcode <= Opcodes.ALOAD) {
                push(Value.UNKNOWN);
            } else if (opcode >= Opcodes.ISTORE && opcode <= Opcodes.ASTORE) {
                pop();
            }
        }

        @Override
        public void visitTypeInsn(final int opcode, final String type) {
            if (opcode == Opcodes.NEW) {
                push(Value.UNKNOWN);
            } else if (opcode == Opcodes.ANEWARRAY || opcode == Opcodes.INSTANCEOF) {
                pop();
                push(Value.UNKNOWN);
            }
        }

        @Override
        public void visitFieldInsn(final int opcode, final String owner, final String name,
                final String descriptor) {
            switch (opcode) {
                case Opcodes.GETSTATIC -> push(new Value(constants.apply(owner + "." + name).orElse(null),
                    owner + "." + name));
                case Opcodes.PUTSTATIC -> pop();
                case Opcodes.GETFIELD -> {
                    pop();
                    push(new Value(null, owner + "." + name));
                }
                default -> pop(2);
            }
        }

        @Override
        public void visitMethodInsn(final int opcode, final String owner, final String name,
                final String descriptor, final boolean isInterface) {
            final int count = Type.getArgumentTypes(descriptor).length;
            final List<Value> arguments = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                arguments.addFirst(pop());
            }
            final Value receiver = opcode == Opcodes.INVOKESTATIC ? Value.UNKNOWN : pop();
            sites.add(new Site(method, owner, name, List.copyOf(arguments), receiver));
            if (Type.getReturnType(descriptor) != Type.VOID_TYPE) {
                push(result(owner, name, arguments, receiver));
            }
        }

        /**
         * Value of a call: {@code String.valueOf}, {@code concat} and {@code formatted} keep a constant beginning.
         */
        private static Value result(final String owner, final String name, final List<Value> arguments,
                final Value receiver) {
            if ("java/lang/String".equals(owner) && ("concat".equals(name) || "formatted".equals(name)
                || "strip".equals(name) || "trim".equals(name)) && receiver.constant()) {
                return new Value(receiver.text(), null);
            }
            if ("java/lang/String".equals(owner) && "valueOf".equals(name) && arguments.size() == 1
                && arguments.getFirst().constant()) {
                return arguments.getFirst();
            }
            return Value.UNKNOWN;
        }

        @Override
        public void visitInvokeDynamicInsn(final String name, final String descriptor, final Handle bootstrap,
                final Object... arguments) {
            final List<Value> values = new ArrayList<>();
            for (int i = 0; i < Type.getArgumentTypes(descriptor).length; i++) {
                values.addFirst(pop());
            }
            if (Type.getReturnType(descriptor) == Type.VOID_TYPE) {
                return;
            }
            if ("makeConcatWithConstants".equals(name) && arguments.length > 0
                && arguments[0] instanceof String recipe) {
                push(new Value(concatenation(recipe, values), null));
            } else {
                push(Value.UNKNOWN);
            }
        }

        /**
         * Constant beginning of a string concatenation: the recipe up to the first unknown argument.
         */
        private static String concatenation(final String recipe, final List<Value> values) {
            final StringBuilder text = new StringBuilder();
            int argument = 0;
            for (final char character : recipe.toCharArray()) {
                if (character == '\u0001') {
                    final Value value = argument < values.size() ? values.get(argument) : Value.UNKNOWN;
                    argument++;
                    if (!value.constant()) {
                        break;
                    }
                    text.append(value.text());
                } else {
                    text.append(character);
                }
            }
            return text.isEmpty() ? null : text.toString();
        }

        @Override
        public void visitLdcInsn(final Object value) {
            push(value instanceof String text ? new Value(text, null) : Value.UNKNOWN);
        }

        @Override
        public void visitJumpInsn(final int opcode, final Label label) {
            if (opcode >= Opcodes.IFEQ && opcode <= Opcodes.IFLE || opcode == Opcodes.IFNULL
                || opcode == Opcodes.IFNONNULL) {
                pop();
            } else if (opcode >= Opcodes.IF_ICMPEQ && opcode <= Opcodes.IF_ACMPNE) {
                pop(2);
            } else if (opcode == Opcodes.JSR) {
                push(Value.UNKNOWN);
            }
        }

        @Override
        public void visitTableSwitchInsn(final int min, final int max, final Label dflt, final Label... labels) {
            pop();
        }

        @Override
        public void visitLookupSwitchInsn(final Label dflt, final int[] keys, final Label[] labels) {
            pop();
        }

        @Override
        public void visitMultiANewArrayInsn(final String descriptor, final int dimensions) {
            pop(dimensions);
            push(Value.UNKNOWN);
        }
    }
}
