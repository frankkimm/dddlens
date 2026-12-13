package de.kimmlingen.dddlens.domain.process;

import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What the code of an application does with processes: who performs which work, which models it deploys, which
 * messages it sends, which errors it throws, which variables it sets and which elements it names.
 *
 * @param performers     performers of work types
 * @param deployments    deployments of models
 * @param uses           further uses of processes in the code
 * @param openPerformers registrations of performers whose work type cannot be told
 * @param unusedPatterns patterns of the configuration that matched nothing, as {@code section: pattern}
 */
public record ProcessCode(List<Performer> performers, List<ProcessDeployment> deployments, List<ProcessCodeUse> uses,
        List<OpenPerformer> openPerformers, List<String> unusedPatterns) {

    /** Code without any process. */
    public static final ProcessCode NONE = new ProcessCode(List.of(), List.of(), List.of(), List.of());

    /**
     * Sorts the components and drops duplicates.
     *
     * @param performers     performers; {@code null} becomes empty
     * @param deployments    deployments; {@code null} becomes empty
     * @param uses           uses; {@code null} becomes empty
     * @param openPerformers open performers; {@code null} becomes empty
     * @param unusedPatterns unused patterns; {@code null} becomes empty
     */
    public ProcessCode {
        unusedPatterns = unusedPatterns == null ? List.of() : unusedPatterns.stream().distinct().sorted().toList();
        performers = sorted(performers, Comparator.comparing((Performer performer) -> performer.type())
            .thenComparing(Performer::method).thenComparing(Performer::kind)
            .thenComparing(performer -> performer.workType().value()));
        deployments = sorted(deployments, Comparator.comparing(ProcessDeployment::toString));
        uses = sorted(uses, Comparator.comparing((ProcessCodeUse use) -> use.type()).thenComparing(ProcessCodeUse::kind)
            .thenComparing(ProcessCodeUse::value).thenComparing(ProcessCodeUse::method));
        openPerformers = sorted(openPerformers, Comparator.comparing((OpenPerformer open) -> open.type())
            .thenComparing(OpenPerformer::method).thenComparing(OpenPerformer::line));
    }

    /**
     * Creates the code without unused patterns.
     *
     * @param performers     performers
     * @param deployments    deployments
     * @param uses           uses
     * @param openPerformers open performers
     */
    public ProcessCode(final List<Performer> performers, final List<ProcessDeployment> deployments,
            final List<ProcessCodeUse> uses, final List<OpenPerformer> openPerformers) {
        this(performers, deployments, uses, openPerformers, null);
    }

    private static <T> List<T> sorted(final List<T> values, final Comparator<T> order) {
        if (values == null) {
            return List.of();
        }
        return values.stream().distinct().sorted(order).toList();
    }

    /**
     * Tells whether the code does nothing with processes.
     *
     * @return {@code true} without performers, deployments, uses and open performers
     */
    public boolean empty() {
        return performers.isEmpty() && deployments.isEmpty() && uses.isEmpty() && openPerformers.isEmpty()
            && unusedPatterns.isEmpty();
    }

    /**
     * Joins the facts of two sources, e.g. of the code and of configured patterns.
     *
     * @param other the other facts
     * @return all facts
     */
    public ProcessCode and(final ProcessCode other) {
        final List<Performer> allPerformers = new ArrayList<>(performers);
        allPerformers.addAll(other.performers);
        final List<ProcessDeployment> allDeployments = new ArrayList<>(deployments);
        allDeployments.addAll(other.deployments);
        final List<ProcessCodeUse> allUses = new ArrayList<>(uses);
        allUses.addAll(other.uses);
        final List<OpenPerformer> allOpen = new ArrayList<>(openPerformers);
        allOpen.addAll(other.openPerformers);
        final List<String> allUnused = new ArrayList<>(unusedPatterns);
        allUnused.addAll(other.unusedPatterns);
        return new ProcessCode(allPerformers, allDeployments, allUses, allOpen, allUnused);
    }

    /**
     * Drops the open performers of some types, e.g. of those whose registrations patterns of the configuration
     * describe.
     *
     * @param types the types
     * @return the code without their open performers
     */
    public ProcessCode withoutOpenIn(final Collection<TypeRef> types) {
        if (types.isEmpty()) {
            return this;
        }
        return new ProcessCode(performers, deployments, uses, openPerformers.stream()
            .filter(open -> !types.contains(open.type())).toList(), unusedPatterns);
    }

    /**
     * Returns the uses of one kind.
     *
     * @param kind the kind
     * @return the uses
     */
    public List<ProcessCodeUse> uses(final ProcessCodeUse.Kind kind) {
        return uses.stream().filter(use -> use.kind() == kind).toList();
    }

    /**
     * How the code names a value, e.g. a work type.
     */
    public enum TypeSource {

        /** Written as text where it is used. */
        LITERAL,

        /** A constant. */
        CONSTANT,

        /** The value a method returns. */
        METHOD,

        /** A value of the configuration of the application. */
        CONFIGURATION,

        /** A pattern of the configuration of dddlens. */
        PATTERN;

        /**
         * Name for exports, e.g. {@code literal}.
         *
         * @return the name in lower case
         */
        public String label() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * A value of the code with the way it is named.
     *
     * @param value    the value
     * @param source   how the code names it
     * @param constant qualified name of the constant that holds it, e.g. {@code com.acme.Jobs.SHIP}; {@code null} if
     *                 unknown or no constant
     */
    public record NamedValue(String value, TypeSource source, String constant) {

        /**
         * Validates the components.
         *
         * @param value    value; not blank, it is stripped
         * @param source   source; {@code null} becomes {@link TypeSource#LITERAL}
         * @param constant constant; {@code /} becomes {@code .}, blank becomes {@code null}
         */
        public NamedValue {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException("a named value needs a value");
            }
            value = value.strip();
            source = source == null ? TypeSource.LITERAL : source;
            constant = constant == null || constant.isBlank() ? null : constant.strip().replace('/', '.');
        }

        /**
         * Creates a value without known constant.
         *
         * @param value  value; not blank, it is stripped
         * @param source source; {@code null} becomes {@link TypeSource#LITERAL}
         */
        public NamedValue(final String value, final TypeSource source) {
            this(value, source, null);
        }

        /**
         * The class that declares the constant holding the value.
         *
         * @return its qualified name; empty without constant
         */
        public Optional<String> constantOwner() {
            if (constant == null || constant.lastIndexOf('.') < 0) {
                return Optional.empty();
            }
            return Optional.of(constant.substring(0, constant.lastIndexOf('.')));
        }
    }

    /**
     * Code that performs work of a process: it subscribes to a work type and carries it out.
     *
     * @param type     the class
     * @param method   the method that carries out the work; empty if the class as a whole does
     * @param workType the work type with the way the code names it
     * @param kind     what kind of work it performs
     * @param line     first line of the method in its source file; 0 if unknown
     */
    public record Performer(TypeRef type, String method, NamedValue workType, Kind kind, int line) {

        /**
         * Validates the components.
         *
         * @param type     class; not {@code null}
         * @param method   method; {@code null} becomes empty
         * @param workType work type; not {@code null}
         * @param kind     kind; {@code null} becomes {@link Kind#STEP}
         * @param line     line; negative becomes 0
         */
        public Performer {
            if (type == null || workType == null) {
                throw new IllegalArgumentException("a performer needs a class and a work type");
            }
            method = method == null ? "" : method;
            kind = kind == null ? Kind.STEP : kind;
            line = Math.max(0, line);
        }

        /**
         * Creates a performer whose line is unknown.
         *
         * @param type     class; not {@code null}
         * @param method   method; {@code null} becomes empty
         * @param workType work type; not {@code null}
         * @param kind     kind; {@code null} becomes {@link Kind#STEP}
         */
        public Performer(final TypeRef type, final String method, final NamedValue workType, final Kind kind) {
            this(type, method, workType, kind, 0);
        }

        /**
         * What kind of work a performer carries out.
         */
        public enum Kind {

            /** The work of a step. */
            STEP,

            /** The work of a companion of a step. */
            COMPANION,

            /** A jump in a process, e.g. to another step. */
            JUMP;

            /**
             * Name for exports, e.g. {@code step}.
             *
             * @return the name in lower case
             */
            public String label() {
                return name().toLowerCase(Locale.ROOT);
            }
        }
    }

    /**
     * A registration of a performer whose work type the analysis cannot tell.
     *
     * @param type   the class that registers it
     * @param method the method that registers it
     * @param file   the source file, or empty
     * @param line   the line, or 0
     * @param reason why the work type cannot be told
     */
    public record OpenPerformer(TypeRef type, String method, String file, int line, String reason) {

        /**
         * Validates the components.
         *
         * @param type   class; not {@code null}
         * @param method method; {@code null} becomes empty
         * @param file   file; {@code null} becomes empty
         * @param line   line; negative becomes 0
         * @param reason reason; {@code null} becomes empty
         */
        public OpenPerformer {
            if (type == null) {
                throw new IllegalArgumentException("an open performer needs a class");
            }
            method = method == null ? "" : method;
            file = file == null ? "" : file;
            line = Math.max(0, line);
            reason = reason == null ? "" : reason;
        }
    }

    /**
     * A deployment of models by the code or the configuration of an application.
     *
     * @param type       the class that deploys, or {@code null} for the configuration
     * @param resources  names or patterns of the deployed resources, e.g. {@code processes/order.bpmn} or
     *                   {@code classpath*:/bpmn/**}{@code /*.bpmn}
     * @param processIds identifiers of the deployed processes
     * @param source     how the code names it
     */
    public record ProcessDeployment(TypeRef type, List<String> resources, List<String> processIds, TypeSource source) {

        /**
         * Normalises the components.
         *
         * @param type       class or {@code null}
         * @param resources  resources; {@code null} becomes empty
         * @param processIds process identifiers; {@code null} becomes empty
         * @param source     source; {@code null} becomes {@link TypeSource#LITERAL}
         */
        public ProcessDeployment {
            resources = resources == null ? List.of() : resources.stream().map(String::strip)
                .filter(text -> !text.isEmpty()).distinct().sorted().toList();
            processIds = processIds == null ? List.of() : processIds.stream().map(String::strip)
                .filter(text -> !text.isEmpty()).distinct().sorted().toList();
            source = source == null ? TypeSource.LITERAL : source;
        }

        /**
         * Tells whether the code deploys models whose names are known only at run time, e.g. handed in through a
         * port.
         *
         * @return {@code true} without resources and process identifiers
         */
        public boolean unnamed() {
            return resources.isEmpty() && processIds.isEmpty();
        }

        /**
         * Tells whether a model at a path is deployed: by its path, by a pattern or by one of its processes.
         *
         * @param model the model
         * @return {@code true} if the deployment covers it
         */
        public boolean covers(final ProcessModel model) {
            if (model.processes().stream().anyMatch(process -> processIds.contains(process.id()))) {
                return true;
            }
            return resources.stream().anyMatch(resource -> ResourcePattern.matches(resource, model.path()));
        }
    }

    /**
     * A further use of processes in the code.
     *
     * @param type   the class
     * @param method the method
     * @param kind   what it does
     * @param value  the name it uses, e.g. of a message, an error code or a variable
     * @param source how the code names it
     */
    public record ProcessCodeUse(TypeRef type, String method, Kind kind, String value, TypeSource source) {

        /**
         * Validates the components.
         *
         * @param type   class; not {@code null}
         * @param method method; {@code null} becomes empty
         * @param kind   kind; not {@code null}
         * @param value  value; not blank, it is stripped
         * @param source source; {@code null} becomes {@link TypeSource#LITERAL}
         */
        public ProcessCodeUse {
            if (type == null || kind == null || value == null || value.isBlank()) {
                throw new IllegalArgumentException("a use of a process needs class, kind and value");
            }
            method = method == null ? "" : method;
            value = value.strip();
            source = source == null ? TypeSource.LITERAL : source;
        }

        /**
         * What the code does with a process.
         */
        public enum Kind {

            /** Publishes a message by its name. */
            PUBLISHES_MESSAGE,

            /** Correlates a message by its name. */
            CORRELATES_MESSAGE,

            /** Starts a process by its identifier. */
            STARTS_PROCESS,

            /** Throws an error by its code. */
            THROWS_ERROR,

            /** Writes a variable. */
            WRITES_VARIABLE,

            /** Names an element by its identifier. */
            USES_ELEMENT_ID;

            /**
             * Name for exports, e.g. {@code throws-error}.
             *
             * @return the name in kebab case
             */
            public String label() {
                return name().toLowerCase(Locale.ROOT).replace('_', '-');
            }
        }
    }
}
