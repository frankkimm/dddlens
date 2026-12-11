package de.kimmlingen.dddlens.adapter.out.java.javalin;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.adapter.HttpEndpoint;
import de.kimmlingen.dddlens.domain.adapter.Operation;
import de.kimmlingen.dddlens.spi.Extension;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.Handle;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;

/**
 * Javalin as technology of Java: routes registered in code with {@code get}, {@code post}, {@code put},
 * {@code patch}, {@code delete} and {@code sse} (server-sent events, read with GET) on the router of Javalin, its
 * routing configuration or {@code ApiBuilder}, with a constant path, also inside groups of {@code path(…)}; a
 * segment {@code *} is a placeholder. The method of the endpoint is the method of a method
 * reference, for a lambda the method that registers it, so that the analysis of calls follows it into the use cases.
 * Routes with a path that is no constant are left out.
 */
public final class JavalinTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-javalin";

    private static final String NAMESPACE = "io/javalin/";
    private static final Set<String> VERBS = Set.of("get", "post", "put", "patch", "delete", "head", "options",
        "sse");
    /** Server-sent events are read with a GET request. */
    private static final String EVENTS = "sse";
    private static final String GROUP = "path";

    /**
     * {@inheritDoc}.
     */
    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public boolean controller(final JavaType type, final JavaCode code) {
        return !type.isInterface() && !type.isAbstract() && !endpoints(type, code).isEmpty();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public List<Operation> endpoints(final JavaType type, final JavaCode code) {
        final Optional<byte[]> bytes = code.classFile(type);
        if (bytes.isEmpty() || !new String(bytes.get(), StandardCharsets.ISO_8859_1)
            .contains(NAMESPACE)) {
            return List.of();
        }
        return routes(bytes.get());
    }

    /**
     * Reads the routes of a class file.
     *
     * @param classFile the bytes
     * @return one operation per route, named after the method of its handler
     */
    static List<Operation> routes(final byte[] classFile) {
        final List<Registration> registrations = new ArrayList<>();
        final Map<String, String> creators = new HashMap<>();
        new ClassReader(classFile).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(final int access, final String name, final String descriptor,
                    final String signature, final String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                    private String constant;
                    private String handler;

                    @Override
                    public void visitLdcInsn(final Object value) {
                        if (value instanceof String text) {
                            constant = text;
                        }
                    }

                    @Override
                    public void visitInvokeDynamicInsn(final String indyName, final String indyDescriptor,
                            final Handle bootstrap, final Object... arguments) {
                        for (final Object argument : arguments) {
                            if (argument instanceof Handle target && target.getDesc().startsWith("(")) {
                                handler = target.getName();
                                creators.putIfAbsent(target.getName(), name);
                            }
                        }
                    }

                    @Override
                    public void visitMethodInsn(final int opcode, final String owner, final String method,
                            final String methodDescriptor, final boolean isInterface) {
                        if (owner.startsWith(NAMESPACE) && methodDescriptor.startsWith("(Ljava/lang/String;")
                            && (VERBS.contains(method) || GROUP.equals(method))) {
                            registrations.add(new Registration(name, method, constant, handler));
                        } else if ("java/util/Objects".equals(owner) && "requireNonNull".equals(method)
                            || "getClass".equals(method)) {
                            // the compiler checks the target of a bound method reference; path and handler stay
                            return;
                        }
                        constant = null;
                        handler = null;
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        final Map<String, String> prefixes = new HashMap<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (final Registration group : registrations) {
                if (GROUP.equals(group.call()) && group.path() != null && group.handler() != null) {
                    final String prefix = join(prefixes.getOrDefault(group.method(), ""), group.path());
                    if (!prefix.equals(prefixes.put(group.handler(), prefix))) {
                        changed = true;
                    }
                }
            }
        }
        final List<Operation> operations = new ArrayList<>();
        final Set<String> seen = new LinkedHashSet<>();
        for (final Registration route : registrations) {
            if (GROUP.equals(route.call()) || route.path() == null) {
                continue;
            }
            final String path = join(prefixes.getOrDefault(route.method(), ""), route.path())
                .replaceAll(":([A-Za-z_][A-Za-z0-9_]*)", "{$1}").replaceAll("(?<=/)\\*(?=/|$)", "{*}");
            final String verb = EVENTS.equals(route.call()) ? "GET" : route.call().toUpperCase(Locale.ROOT);
            // the names of lambda methods depend on the compiler; the analysis of calls counts a lambda for the
            // method that creates it
            final String handler = route.handler() == null || synthetic(route.handler())
                ? creator(route.method(), creators) : route.handler();
            if (seen.add(verb + " " + path)) {
                operations.add(new Operation(handler, "void", List.of(), new HttpEndpoint(verb, "", path)));
            }
        }
        return operations;
    }

    private static boolean synthetic(final String method) {
        return method.startsWith("lambda$");
    }

    /** The first method that is no lambda, following the methods that create the lambdas. */
    private static String creator(final String method, final Map<String, String> creators) {
        String current = method;
        for (int step = 0; synthetic(current) && creators.containsKey(current) && step < creators.size(); step++) {
            current = creators.get(current);
        }
        return current;
    }

    private static String join(final String prefix, final String path) {
        final String left = prefix.endsWith("/") ? prefix.substring(0, prefix.length() - 1) : prefix;
        final String right = path.startsWith("/") || path.isEmpty() ? path : "/" + path;
        return left + right;
    }

    /**
     * A call that registers a route or a group.
     *
     * @param method  the method that makes the call
     * @param call    {@code get}, {@code post} … or {@code path}
     * @param path    the constant path; {@code null} if none
     * @param handler the method the handler or the group runs; {@code null} if none
     */
    private record Registration(String method, String call, String path, String handler) {
    }
}
