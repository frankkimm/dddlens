package de.kimmlingen.dddlens.adapter.out.java.zeebe;

import de.kimmlingen.dddlens.adapter.out.java.api.CallSite;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaAnnotation;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaCode;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaField;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaMethod;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.api.JavaType;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import de.kimmlingen.dddlens.domain.process.ProcessCode.NamedValue;
import de.kimmlingen.dddlens.domain.process.ProcessCode.OpenPerformer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.Performer;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessCodeUse;
import de.kimmlingen.dddlens.domain.process.ProcessCode.ProcessDeployment;
import de.kimmlingen.dddlens.domain.process.ProcessCode.TypeSource;
import de.kimmlingen.dddlens.spi.Extension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The Zeebe engine of Camunda 8 through its Java client and its Spring SDK: job workers by annotation and by
 * registration with the client, deployments of models, published and correlated messages, started processes, thrown
 * errors, set variables and named elements. A job type named by the result of a method without parameters, e.g. of
 * an interface, counts once per implementation in the analysed code; that implementation performs the step.
 */
public class ZeebeTechnology implements JavaTechnology {

    /** Identifier of the technology. */
    public static final String ID = "java-zeebe";

    /** Packages of the clients, as internal names. */
    private static final List<String> CLIENTS = List.of("io/camunda/client/", "io/camunda/zeebe/client/",
        "io/camunda/spring/client/", "io/camunda/zeebe/spring/client/");

    private static final List<String> JOB_WORKER = List.of("io.camunda.client.annotation.JobWorker",
        "io.camunda.spring.client.annotation.JobWorker", "io.camunda.zeebe.spring.client.annotation.JobWorker");

    private static final List<String> DEPLOYMENT = List.of("io.camunda.client.annotation.Deployment",
        "io.camunda.spring.client.annotation.Deployment", "io.camunda.zeebe.spring.client.annotation.Deployment");

    /** Calls that name a deployed resource, with the index of the argument that names it; -1 for the last. */
    private static final Map<String, Integer> RESOURCES = Map.of("addResourceFromClasspath", 0, "addResourceFile", 0,
        "addResourceBytes", -1, "addResourceStream", -1, "addResourceString", -1, "addResourceStringUtf8", -1,
        "addProcessModel", -1);

    /** Methods of the client that name an element of a process by its identifier. */
    private static final Set<String> ELEMENTS = Set.of("elementId", "activateElement", "startBeforeElement");

    private static final Set<String> MAPS = Set.of("java/util/Map", "java/util/HashMap", "java/util/LinkedHashMap");

    /**
     * Creates the technology; the {@link java.util.ServiceLoader} needs a constructor without arguments.
     */
    public ZeebeTechnology() {
        // nothing to prepare
    }

    @Override
    public Extension describe() {
        return Extension.builtInTechnology(ID, "java");
    }

    @Override
    public Set<String> recognisedTypes() {
        return Set.copyOf(JOB_WORKER);
    }

    @Override
    public ProcessCode processes(final JavaCode code) {
        final List<Performer> performers = new ArrayList<>();
        final List<ProcessDeployment> deployments = new ArrayList<>();
        final List<ProcessCodeUse> uses = new ArrayList<>();
        final List<OpenPerformer> open = new ArrayList<>();
        for (final JavaType type : code.types()) {
            final TypeRef ref = TypeRef.of(type.name());
            type.annotation(DEPLOYMENT).ifPresent(deployment -> deployments.add(new ProcessDeployment(ref,
                deployment.texts("resources"), List.of(), TypeSource.LITERAL)));
            for (final JavaMethod method : type.methods()) {
                method.annotation(JOB_WORKER).ifPresent(worker -> performers.add(annotated(ref, method, worker)));
            }
            final List<CallSite> calls = code.calls(type);
            for (final CallSite site : calls) {
                if (site.ownerStartsWith(CLIENTS) && !site.arguments().isEmpty()) {
                    read(code, ref, site, calls, performers, deployments, uses, open);
                } else if (wrapper(code, site)) {
                    wrapped(code, ref, site, performers, open);
                }
            }
        }
        return new ProcessCode(performers, deployments, uses, open);
    }

    /** A worker by annotation: the job type, by default the name of the method. */
    private static Performer annotated(final TypeRef type, final JavaMethod method, final JavaAnnotation worker) {
        final String text = worker.text("type").filter(value -> !value.isBlank()).orElse(null);
        if (text == null) {
            return new Performer(type, method.name(), new NamedValue(method.name(), TypeSource.METHOD),
                Performer.Kind.STEP, method.line());
        }
        final TypeSource source = text.startsWith("${") ? TypeSource.CONFIGURATION : TypeSource.LITERAL;
        return new Performer(type, method.name(), new NamedValue(text.strip(), source), Performer.Kind.STEP,
            method.line());
    }

    private static void read(final JavaCode code, final TypeRef type, final CallSite site, final List<CallSite> calls,
            final List<Performer> performers, final List<ProcessDeployment> deployments,
            final List<ProcessCodeUse> uses, final List<OpenPerformer> open) {
        final String name = site.name();
        if ("jobType".equals(name)) {
            final List<Valued> values = traced(code, type, site, site.arguments().getFirst(), calls);
            if (values.isEmpty()) {
                open.add(new OpenPerformer(type, site.method(), file(type), site.line(),
                    "the job type is known only at run time"));
            }
            values.forEach(found -> performers.add(new Performer(found.type() == null ? type : found.type(),
                found.type() == null ? site.method() : found.method(), found.value(), Performer.Kind.STEP)));
        } else if (RESOURCES.containsKey(name)) {
            final int index = RESOURCES.get(name) < 0 ? site.arguments().size() - 1 : RESOURCES.get(name);
            final List<Valued> values = values(code, site.arguments().get(index));
            // a name known only at run time, e.g. handed in through a port: the code deploys models of the
            // application itself, as an application without a deployment in its code does
            values.forEach(found -> deployments.add(new ProcessDeployment(type, List.of(found.value().value()),
                List.of(), found.value().source())));
            if (values.isEmpty()) {
                deployments.add(new ProcessDeployment(type, List.of(), List.of(), TypeSource.LITERAL));
            }
        } else if ("messageName".equals(name)) {
            use(code, type, site, ProcessCodeUse.Kind.PUBLISHES_MESSAGE, uses);
        } else if ("bpmnProcessId".equals(name)) {
            use(code, type, site, ProcessCodeUse.Kind.STARTS_PROCESS, uses);
        } else if ("errorCode".equals(name)) {
            use(code, type, site, ProcessCodeUse.Kind.THROWS_ERROR, uses);
        } else if (ELEMENTS.contains(name)) {
            use(code, type, site, ProcessCodeUse.Kind.USES_ELEMENT_ID, uses);
        } else if ("variable".equals(name) && site.arguments().size() == 2) {
            use(code, type, site, ProcessCodeUse.Kind.WRITES_VARIABLE, uses);
        } else if ("variables".equals(name)) {
            // the keys of the maps the same method builds are the names of the variables
            for (final CallSite other : calls) {
                if (other.method().equals(site.method()) && MAPS.contains(other.owner())) {
                    keys(other).forEach(key -> uses.add(new ProcessCodeUse(type, site.method(),
                        ProcessCodeUse.Kind.WRITES_VARIABLE, key, TypeSource.LITERAL)));
                }
            }
        }
    }

    /**
     * Tells whether a call registers a worker through a class outside the analysed code, e.g. a helper of a library:
     * the call hands over a job handler, as a registration with the client does.
     */
    private static boolean wrapper(final JavaCode code, final CallSite site) {
        final String owner = site.owner().replace('/', '.');
        return !site.ownerStartsWith(CLIENTS) && code.types().stream().noneMatch(own -> own.name().equals(owner))
            && site.arguments().stream().anyMatch(argument -> argument.type() != null
                && argument.type().endsWith(".worker.JobHandler")
                && CLIENTS.stream().anyMatch(client -> argument.type().startsWith(client.replace('/', '.'))));
    }

    /**
     * A registration through a wrapper: the arguments with a value name the job type; without one the registration
     * stays open.
     */
    private static void wrapped(final JavaCode code, final TypeRef type, final CallSite site,
            final List<Performer> performers, final List<OpenPerformer> open) {
        final List<Valued> values = site.arguments().stream().filter(argument -> argument.type() == null
            || !argument.type().endsWith(".worker.JobHandler")).flatMap(argument -> values(code, argument).stream())
            .toList();
        if (values.isEmpty()) {
            open.add(new OpenPerformer(type, site.method(), file(type), site.line(), "registered through "
                + site.owner().replace('/', '.') + "." + site.name()));
        }
        values.forEach(found -> performers.add(new Performer(found.type() == null ? type : found.type(),
            found.type() == null ? site.method() : found.method(), found.value(), Performer.Kind.STEP)));
    }

    /** The source file of a class below the source folder, e.g. {@code com/acme/Workers.java}. */
    private static String file(final TypeRef type) {
        final String name = type.qualifiedName();
        final int dollar = name.indexOf('$');
        return (dollar < 0 ? name : name.substring(0, dollar)).replace('.', '/') + ".java";
    }

    /** Keys of {@code Map.of(k, v, …)}, {@code Map.entry(k, v)} and {@code put(k, v)} with constant text. */
    private static List<String> keys(final CallSite site) {
        final List<String> keys = new ArrayList<>();
        if ("of".equals(site.name()) || "entry".equals(site.name()) || "put".equals(site.name())) {
            for (int i = 0; i + 1 < site.arguments().size(); i += 2) {
                Optional.ofNullable(site.arguments().get(i).nonBlankText()).ifPresent(keys::add);
            }
        }
        return keys;
    }

    private static void use(final JavaCode code, final TypeRef type, final CallSite site,
            final ProcessCodeUse.Kind kind, final List<ProcessCodeUse> uses) {
        values(code, site.arguments().getFirst()).forEach(found -> uses.add(new ProcessCodeUse(
            found.type() == null ? type : found.type(), found.type() == null ? site.method() : found.method(), kind,
            found.value().value(), found.value().source())));
    }

    /**
     * The values of an argument; for a parameter of the calling method, the values the class itself hands to that
     * parameter where it calls the method, e.g. a helper that registers a worker for each job type it is called with.
     */
    private static List<Valued> traced(final JavaCode code, final TypeRef type, final CallSite site,
            final CallSite.Argument argument, final List<CallSite> calls) {
        final List<Valued> direct = values(code, argument);
        if (!direct.isEmpty() || argument.parameter() < 0) {
            return direct;
        }
        final List<Valued> result = new ArrayList<>();
        for (final CallSite caller : calls) {
            if (caller.name().equals(site.method()) && caller.owner().replace('/', '.').equals(type.qualifiedName())
                && caller.arguments().size() > argument.parameter()) {
                result.addAll(values(code, caller.arguments().get(argument.parameter())));
            }
        }
        return result;
    }

    /**
     * The values of an argument: a text, a constant, a configuration key, or the results of a method without
     * parameters in each implementation of its type in the analysed code.
     */
    static List<Valued> values(final JavaCode code, final CallSite.Argument argument) {
        if (argument.nonBlankText() != null) {
            final String text = argument.nonBlankText();
            final TypeSource source = text.startsWith("${") ? TypeSource.CONFIGURATION
                : argument.field() != null ? TypeSource.CONSTANT : TypeSource.LITERAL;
            return List.of(new Valued(new NamedValue(text, source, source == TypeSource.CONSTANT ? argument.field()
                : null), null, ""));
        }
        if (argument.call() == null) {
            return List.of();
        }
        final int hash = argument.call().indexOf('#');
        final String owner = argument.call().substring(0, hash);
        final String method = argument.call().substring(hash + 1);
        final List<Valued> result = new ArrayList<>();
        for (final JavaType candidate : code.types()) {
            if (candidate.isInterface() || !candidate.name().equals(owner)
                && !code.allSupertypes(candidate).contains(owner)) {
                continue;
            }
            code.returns(candidate).stream().filter(found -> found.method().equals(method)).findFirst()
                .ifPresent(found -> {
                    if (found.value().nonBlankText() != null) {
                        result.add(new Valued(new NamedValue(found.value().nonBlankText(), TypeSource.METHOD),
                            TypeRef.of(candidate.name()), method));
                    } else {
                        result.addAll(components(code, candidate, found.value().field()));
                    }
                });
        }
        return result;
    }

    /**
     * The values a component of a record, or a field of a value type set by its constructor, gets where the analysed
     * code creates it: the argument at the position of the field, with the creating class and method.
     */
    private static List<Valued> components(final JavaCode code, final JavaType owner, final String field) {
        if (field == null) {
            return List.of();
        }
        final String qualified = field.replace('/', '.');
        final int dot = qualified.lastIndexOf('.');
        if (dot < 0 || !qualified.substring(0, dot).equals(owner.name())) {
            return List.of();
        }
        final String name = qualified.substring(dot + 1);
        final List<String> fields = owner.instanceFields().stream().map(JavaField::name).toList();
        final int position = fields.indexOf(name);
        if (position < 0 || !owner.isRecord() && owner.instanceFields().size() != 1) {
            return List.of();
        }
        final List<Valued> result = new ArrayList<>();
        for (final JavaType creator : code.types()) {
            for (final CallSite site : code.calls(creator)) {
                if ("<init>".equals(site.name()) && site.owner().replace('/', '.').equals(owner.name())
                    && site.arguments().size() == fields.size()) {
                    final CallSite.Argument value = site.arguments().get(position);
                    if (value.nonBlankText() != null) {
                        result.add(new Valued(new NamedValue(value.nonBlankText(), value.field() != null
                            ? TypeSource.CONSTANT : TypeSource.LITERAL, value.field()), TypeRef.of(creator.name()),
                            site.method()));
                    }
                }
            }
        }
        return result;
    }

    /**
     * A value with the class that names it, if not the calling one.
     *
     * @param value  the value
     * @param type   the implementation whose method returns it, or {@code null} for the calling class
     * @param method the method of the implementation
     */
    record Valued(NamedValue value, TypeRef type, String method) {
    }
}
