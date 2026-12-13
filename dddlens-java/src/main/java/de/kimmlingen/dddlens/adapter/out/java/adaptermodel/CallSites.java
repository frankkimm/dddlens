package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
 * known: string constants, {@code static final} string fields, string concatenations with a constant beginning and
 * fields of the class (whose annotations or constructor parameters may name a resource or a configuration key).
 * Values pass through local variables and through calls that make an object from their first argument, e.g. a
 * destination from its name. Everything else is unknown.
 *
 * <p>The operand stack is followed straight through each method; branches are not merged, a local variable keeps
 * the value stored last. That is enough for the usual form of a call whose arguments are written in place or in a
 * variable just before, and never executes any code.
 */
final class CallSites {

    /**
     * Value of an argument or receiver.
     *
     * @param text      constant text, or for a concatenation its constant beginning; {@code null} if unknown
     * @param field     field the value was read from as {@code owner.name} (internal owner name), or {@code null}
     * @param parameter index of the parameter of the calling method the value comes from, {@code -1} if none
     * @param type      internal name of the type the code knows for the value, e.g. from {@code new}, a cast, a
     *                  field, a parameter or the result of a call; {@code null} if unknown or not an object
     * @param call      for the result of a call of a method without parameters, the called method as
     *                  {@code internalOwner#name}; {@code null} otherwise
     */
    record Value(String text, String field, int parameter, String type, String call) {

        private static final Value UNKNOWN = new Value(null, null);

        /**
         * Creates a value that does not come from a parameter.
         *
         * @param text  constant text or {@code null}
         * @param field field or {@code null}
         */
        Value(final String text, final String field) {
            this(text, field, -1, null, null);
        }

        /**
         * Creates a value that is not the result of a call.
         *
         * @param text      constant text or {@code null}
         * @param field     field or {@code null}
         * @param parameter index of the parameter or {@code -1}
         * @param type      internal name of the type or {@code null}
         */
        Value(final String text, final String field, final int parameter, final String type) {
            this(text, field, parameter, type, null);
        }

        /**
         * Creates a value of a type, without text, field or parameter.
         *
         * @param type internal name of the type, or a descriptor of an object or array type
         * @return the value; {@link #UNKNOWN} for primitive types
         */
        static Value ofType(final String type) {
            final String name = internalName(type);
            return name == null ? UNKNOWN : new Value(null, null, -1, name);
        }

        /**
         * The same value with the type the code knows for it.
         *
         * @param known internal name or descriptor; {@code null} keeps the type
         * @return the value
         */
        Value typed(final String known) {
            final String name = internalName(known);
            return name == null ? this : new Value(text, field, parameter, name, call);
        }

        /** Internal name of an object type from an internal name or a descriptor; {@code null} for primitives. */
        private static String internalName(final String type) {
            if (type == null || type.isEmpty()) {
                return null;
            }
            if (type.startsWith("L") && type.endsWith(";")) {
                return type.substring(1, type.length() - 1);
            }
            if (type.startsWith("[")) {
                return type;
            }
            return type.length() == 1 && "ZBCSIJFDV".contains(type) ? null : type;
        }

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
     * @param line      source line of the call; 0 if the class file names none
     */
    record Site(String method, String owner, String name, List<Value> arguments, Value receiver, int line) {
    }

    /**
     * A field of the class that a constructor sets from one of its parameters.
     *
     * @param field       name of the field
     * @param constructor descriptor of the constructor
     * @param parameter   index of the parameter
     */
    record Assignment(String field, String constructor, int parameter) {
    }

    /**
     * A comparison of a field of the class with a constant of an enum that a branch depends on, e.g.
     * {@code routing == Routing.MULTICAST}.
     *
     * @param field    name of the field of the class
     * @param constant name of the enum constant
     * @param equal    {@code true} in the branch where both are the same
     */
    record Condition(String field, String constant, boolean equal) {
    }

    /**
     * A call of a factory of the technologies, e.g. the creation of a queue from an address.
     *
     * @param method    name of the calling method
     * @param factory   name of the factory method, e.g. {@code createQueue}
     * @param argument  value of its first argument
     * @param condition comparison the branch of the call depends on, or {@code null}
     */
    record Creation(String method, String factory, Value argument, Condition condition) {
    }

    /**
     * What is read from a class.
     *
     * @param sites       calls in order of the methods and of their position
     * @param assignments fields set from constructor parameters, by field name; the first constructor counts
     * @param creations   calls of factories in order of the methods and of their position
     * @param returns     values the methods without parameters return, in order of the methods
     */
    record Read(List<Site> sites, Map<String, Assignment> assignments, List<Creation> creations,
            List<Return> returns) {
    }

    /**
     * A value a method without parameters returns.
     *
     * @param method name of the method
     * @param value  the value
     */
    record Return(String method, Value value) {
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
        return read(classFile, constants, Set.of()).sites();
    }

    /**
     * Reads the calls of a class and the fields its constructors set from their parameters.
     *
     * @param classFile bytes of the class file
     * @param constants finds the value of a {@code static final} string field, given as {@code owner.name}
     * @param factories calls whose result carries the value of their first argument, as
     *                  {@code internalOwner#method}, e.g. {@code jakarta/jms/Session#createQueue}
     * @return calls and assignments
     */
    static Read read(final byte[] classFile, final Function<String, Optional<String>> constants,
            final Set<String> factories) {
        final List<Site> sites = new ArrayList<>();
        final Map<String, Assignment> assignments = new HashMap<>();
        final List<Creation> creations = new ArrayList<>();
        final List<Return> returns = new ArrayList<>();
        final ClassReader reader = new ClassReader(classFile);
        final String self = reader.getClassName();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                if ((access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_BRIDGE)) != 0 && !name.startsWith("lambda$")) {
                    return null;
                }
                return new StackVisitor(new Context(self, name, descriptor, (access & Opcodes.ACC_STATIC) != 0),
                    constants, factories, sites, assignments, creations, returns);
            }
        }, ClassReader.SKIP_FRAMES);
        return new Read(sites, Map.copyOf(assignments), List.copyOf(creations), List.copyOf(returns));
    }

    /**
     * Reads the string constants a class declares: of {@code final} fields from their constant value, of
     * {@code static final} fields also from a constant stored in them by the static initializer.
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
                if (value instanceof String text && (access & Opcodes.ACC_FINAL) != 0) {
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
     * The method a visitor follows.
     *
     * @param self       internal name of the class
     * @param name       name of the method
     * @param descriptor descriptor of the method
     * @param isStatic   whether the method is static
     */
    private record Context(String self, String name, String descriptor, boolean isStatic) {
    }

    /**
     * Follows the operand stack and the local variables of one method.
     */
    private static final class StackVisitor extends MethodVisitor {

        private final Context context;
        private final String method;
        private final Function<String, Optional<String>> constants;
        private final Set<String> factories;
        private final List<Site> sites;
        private final Map<String, Assignment> assignments;
        private final List<Creation> creations;
        private final List<Return> returns;
        private final Deque<Value> stack = new ArrayDeque<>();
        private final Map<Integer, Value> locals = new HashMap<>();

        /** Source line of the instructions being read; 0 before the first line number. */
        private int line;

        /** Comparison of the branch being followed, or {@code null} outside such a branch. */
        private Condition condition;

        /** Start of the other branch of {@link #condition}. */
        private Label otherBranch;

        /** Where both branches of {@link #condition} meet again; {@code null} until the first branch jumps there. */
        private Label join;

        StackVisitor(final Context context, final Function<String, Optional<String>> constants,
                final Set<String> factories, final List<Site> sites, final Map<String, Assignment> assignments,
                final List<Creation> creations, final List<Return> returns) {
            super(Opcodes.ASM9);
            this.returns = returns;
            this.context = context;
            this.method = enclosing(context.name());
            this.constants = constants;
            this.factories = factories;
            this.sites = sites;
            this.assignments = assignments;
            this.creations = creations;
            int slot = context.isStatic() ? 0 : 1;
            final Type[] parameters = Type.getArgumentTypes(context.descriptor());
            for (int index = 0; index < parameters.length; index++) {
                locals.put(slot, new Value(null, null, index, null).typed(parameters[index].getDescriptor()));
                slot += parameters[index].getSize();
            }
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
                if (opcode == Opcodes.ARETURN && context.descriptor().startsWith("()") && !stack.isEmpty()) {
                    returns.add(new Return(context.name(), stack.peek()));
                }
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
                push(locals.getOrDefault(index, Value.UNKNOWN));
            } else if (opcode >= Opcodes.ISTORE && opcode <= Opcodes.ASTORE) {
                locals.put(index, pop());
            }
        }

        @Override
        public void visitIincInsn(final int index, final int increment) {
            locals.put(index, Value.UNKNOWN);
        }

        @Override
        public void visitTypeInsn(final int opcode, final String type) {
            if (opcode == Opcodes.NEW) {
                push(Value.ofType(type));
            } else if (opcode == Opcodes.ANEWARRAY || opcode == Opcodes.INSTANCEOF) {
                pop();
                push(Value.UNKNOWN);
            } else if (opcode == Opcodes.CHECKCAST) {
                // the value stays, now known as the type it is cast to
                push(pop().typed(type));
            }
        }

        @Override
        public void visitFieldInsn(final int opcode, final String owner, final String name,
                final String descriptor) {
            switch (opcode) {
                case Opcodes.GETSTATIC -> push(new Value(constants.apply(owner + "." + name).orElse(null),
                    owner + "." + name).typed(descriptor));
                case Opcodes.PUTSTATIC -> pop();
                case Opcodes.GETFIELD -> {
                    pop();
                    push(new Value(null, owner + "." + name).typed(descriptor));
                }
                default -> {
                    final Value value = pop();
                    pop();
                    if ("<init>".equals(context.name()) && owner.equals(context.self()) && value.parameter() >= 0) {
                        assignments.putIfAbsent(name, new Assignment(name, context.descriptor(),
                            value.parameter()));
                    }
                }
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
            sites.add(new Site(method, owner, name, List.copyOf(arguments), receiver, line));
            if ("<init>".equals(name) && !arguments.isEmpty() && factories.contains(owner + "#<init>")
                && !stack.isEmpty()) {
                // new Type(value): the created object, still on the stack below the consumed copy, carries the value
                creations.add(new Creation(method, owner.substring(owner.lastIndexOf('/') + 1),
                    arguments.getFirst(), condition));
                pop();
                push(arguments.getFirst());
            }
            if (Type.getReturnType(descriptor) != Type.VOID_TYPE) {
                final Value result = result(owner, name, arguments, receiver);
                // a value passed on keeps the type it had; anything else is known by the declared result
                push(result.type() == null ? result.typed(Type.getReturnType(descriptor).getDescriptor()) : result);
            }
        }

        /**
         * Value of a call: {@code String.valueOf}, {@code concat} and {@code formatted} keep a constant beginning;
         * a factory of the technologies passes on the value of its first argument.
         */
        private Value result(final String owner, final String name, final List<Value> arguments,
                final Value receiver) {
            if ("java/lang/String".equals(owner) && ("concat".equals(name) || "formatted".equals(name)
                || "strip".equals(name) || "trim".equals(name)) && receiver.constant()) {
                return new Value(receiver.text(), null);
            }
            if ("java/lang/String".equals(owner) && "valueOf".equals(name) && arguments.size() == 1
                && arguments.getFirst().constant()) {
                return arguments.getFirst();
            }
            if (!arguments.isEmpty() && factories.contains(owner + "#" + name)) {
                creations.add(new Creation(method, name, arguments.getFirst(), condition));
                return arguments.getFirst();
            }
            return arguments.isEmpty() ? new Value(null, null, -1, null, owner + "#" + name) : Value.UNKNOWN;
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
            } else if ("java/lang/invoke/LambdaMetafactory".equals(bootstrap.getOwner())) {
                // a lambda or method reference: its type is the functional interface it implements
                push(new Value(null, null, -1, Type.getReturnType(descriptor).getInternalName(), null));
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
            } else if (opcode == Opcodes.IF_ACMPEQ || opcode == Opcodes.IF_ACMPNE) {
                final Value second = pop();
                final Value first = pop();
                final Condition compared = comparison(first, second, opcode == Opcodes.IF_ACMPNE);
                if (compared != null && condition == null) {
                    condition = compared;
                    otherBranch = label;
                    join = null;
                }
            } else if (opcode >= Opcodes.IF_ICMPEQ && opcode <= Opcodes.IF_ICMPLE) {
                pop(2);
            } else if (opcode == Opcodes.JSR) {
                push(Value.UNKNOWN);
            } else if (opcode == Opcodes.GOTO && condition != null && join == null) {
                join = label;
            }
        }

        /**
         * A comparison of a field of the class with a constant of an enum: one value is read from a field of the class,
         * the other from a static field of another type. The branch that falls through is the one where they are the
         * same if the jump happens when they differ.
         */
        private Condition comparison(final Value first, final Value second, final boolean fallThroughEqual) {
            final String own = context.self() + ".";
            final Value field = first.field() != null && first.field().startsWith(own) ? first
                : second.field() != null && second.field().startsWith(own) ? second : null;
            final Value constant = field == first ? second : first;
            if (field == null || constant.field() == null || constant.field().startsWith(own)
                || constant.text() != null) {
                return null;
            }
            return new Condition(field.field().substring(own.length()),
                constant.field().substring(constant.field().lastIndexOf('.') + 1), fallThroughEqual);
        }

        @Override
        public void visitLineNumber(final int number, final Label start) {
            line = number;
        }

        @Override
        public void visitLabel(final Label label) {
            if (condition == null) {
                return;
            }
            if (label == otherBranch) {
                // without a jump to a join the first branch ended the method; the rest is the other branch
                condition = new Condition(condition.field(), condition.constant(), !condition.equal());
                otherBranch = null;
            } else if (label == join && otherBranch == null) {
                condition = null;
                join = null;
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
