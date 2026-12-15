package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.adapter.out.java.processpattern.ProcessPatterns;
import de.kimmlingen.dddlens.adapter.out.java.settings.ApplicationSettingsAdapter;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterSourcePort;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.ProcessesConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceReport;
import de.kimmlingen.dddlens.domain.adapter.AdapterModel;
import de.kimmlingen.dddlens.domain.adapter.UnresolvedInterface;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import de.kimmlingen.dddlens.domain.process.ProcessCode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Reads the adapters at the edges of the application from the class files of the analysed entries and the class
 * path, with the Java technologies of the run. Without the section {@code adapters} of the configuration only the
 * interfaces of the system are read: controllers and resources, clients, message channels and the database. Classes
 * whose interface could not be recognised are named as unresolved: those from sources that miss a type of a framework,
 * and inbound adapters that extend or implement a missing type directly, which may declare their interface.
 */
public class AdapterModelAdapter implements AdapterSourcePort {

    private final List<JavaTechnology> technologies;

    /**
     * Creates the adapter with all technologies shipped with dddlens.
     */
    public AdapterModelAdapter() {
        this(shippedTechnologies());
    }

    /**
     * Returns all technologies found on the class path of dddlens, in the order of their identifiers.
     *
     * @return the technologies
     */
    public static List<JavaTechnology> shippedTechnologies() {
        return JavaTechnologies.shipped();
    }

    /**
     * Creates the adapter with the technologies of a run.
     *
     * @param technologies the enabled technologies, in the order of their identifiers
     */
    public AdapterModelAdapter(final List<JavaTechnology> technologies) {
        this.technologies = List.copyOf(technologies);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AdapterModel read(final ArchitectureModel model, final DddlensConfiguration configuration,
            final AnalysisInput input) {
        final AdapterModel adapters;
        final List<UnresolvedInterface> unresolved;
        try (CodeTypes code = new CodeTypes(input, configuration.basePackage(), CodeTypes.outside(configuration))) {
            final JavaTechnologies javaTechnologies = new JavaTechnologies(technologies, code, new CallSiteCache(code),
                configuration.basePackage(), input.analysisEntries());
            final ProcessesConfig processes = configuration.processes();
            final ProcessCode configured = processes.enabled() && (!processes.workers().isEmpty()
                || !processes.deployments().isEmpty()) ? ProcessPatterns.read(processes, javaTechnologies.code(),
                    new ApplicationSettingsAdapter().read(input)) : ProcessCode.NONE;
            final AdapterModel read = new AdapterFactsReader(code, javaTechnologies, configuration, model, configured)
                .read();
            adapters = read.withProcessCode(read.processCode().withoutOpenIn(ProcessPatterns.registrars(processes)));
            unresolved = new ArrayList<>(unresolved(input, configuration.basePackage()));
            final Set<UnresolvedInterface> known = new HashSet<>(unresolved);
            missingSupertypes(code, configuration, input).stream()
                .filter(entry -> !known.contains(new UnresolvedInterface(entry.type(), entry.missingType())))
                .forEach(unresolved::add);
        }
        return adapters.withUnresolved(unresolved);
    }

    /**
     * Inbound adapters that extend or implement a missing type directly, e.g. an interface generated from a
     * description of interfaces that holds the annotations of the endpoints. A class counts as inbound adapter in the
     * package of the inbound adapters of the configuration or when it serves HTTP: it carries an HTTP annotation of a
     * technology or uses its types.
     */
    private List<UnresolvedInterface> missingSupertypes(final CodeTypes code, final DddlensConfiguration configuration,
            final AnalysisInput input) {
        final SourceReport sources = input.basis() == null ? null : input.basis().sources();
        final TechnologyHints.Builder builder = TechnologyHints.builder();
        technologies.forEach(technology -> technology.hints(builder));
        final TechnologyHints hints = builder.build();
        final DddlensConfiguration.AdaptersConfig adapters = configuration.adapters();
        final PackagePattern inPackage = adapters == null || adapters.inPackage() == null ? null
            : PackagePattern.relativeTo(configuration.basePackage(), adapters.inPackage());
        final List<UnresolvedInterface> result = new ArrayList<>();
        for (final TypeDescription type : code.types().values()) {
            final Set<String> missing = new TreeSet<>();
            if (sources != null) {
                missing.addAll(sources.missingSupertypes().getOrDefault(type.getName(), new TreeSet<>()));
            }
            missing.addAll(code.missingDirectSupertypes(type));
            if (missing.isEmpty()) {
                continue;
            }
            if (type.isInterface()) {
                // a REST client extending a generated interface the build did not produce: its operations can come
                // from the specification whose tag names that interface
                if (client(type)) {
                    missing.forEach(name -> result.add(new UnresolvedInterface(TypeRef.of(type.getName()),
                        simple(name), UnresolvedInterface.Reason.MISSING_SUPERTYPE)));
                }
                continue;
            }
            if (type.isAbstract()) {
                continue;
            }
            if (inPackage != null && inPackage.matches(AdapterTypes.packageName(type)) || servesHttp(type, hints)) {
                missing.forEach(name -> result.add(new UnresolvedInterface(TypeRef.of(type.getName()), simple(name),
                    UnresolvedInterface.Reason.MISSING_SUPERTYPE)));
            }
        }
        return result;
    }

    /** Whether an interface carries an annotation of a technology, e.g. the one of a REST client. */
    private boolean client(final TypeDescription type) {
        return names(() -> type.getDeclaredAnnotations().asTypeList().stream().map(TypeDescription::getName))
            .anyMatch(name -> JavaTechnologies.recognises(technologies, name));
    }

    /** Whether a class carries an HTTP annotation of a technology or uses types of an HTTP technology. */
    private static boolean servesHttp(final TypeDescription type, final TechnologyHints hints) {
        final Stream<Supplier<Stream<String>>> parts = Stream.of(
            () -> type.getDeclaredAnnotations().asTypeList().stream().map(TypeDescription::getName),
            () -> type.getDeclaredMethods().stream().flatMap(method -> Stream.concat(
                Stream.of(method.getReturnType().asErasure().getName()),
                method.getParameters().asTypeList().asErasures().stream().map(TypeDescription::getName))),
            () -> type.getDeclaredFields().stream().map(field -> field.getType().asErasure().getName()));
        return parts.anyMatch(part -> names(part).anyMatch(name -> hints.httpAnnotations().contains(name)
            || hints.httpPackages().stream().anyMatch(name::startsWith)));
    }

    /** The names of a part of a class; none if a type of it cannot be resolved. */
    private static Stream<String> names(final Supplier<Stream<String>> part) {
        try {
            return part.get().toList().stream();
        } catch (final IllegalStateException e) {
            return Stream.empty();
        }
    }

    private static String simple(final String name) {
        return name.substring(name.lastIndexOf('.') + 1).replace('$', '.');
    }

    /**
     * Own classes that refer to a missing type dddlens recognises interfaces by.
     */
    private List<UnresolvedInterface> unresolved(final AnalysisInput input, final String basePackage) {
        final SourceReport sources = input.basis() == null ? null : input.basis().sources();
        if (sources == null) {
            return List.of();
        }
        final String prefix = basePackage.isEmpty() ? "" : basePackage + ".";
        final List<UnresolvedInterface> result = new ArrayList<>();
        for (final Map.Entry<String, SortedSet<String>> missing : sources.missingTypes().entrySet()) {
            if (JavaTechnologies.recognises(technologies, missing.getKey())) {
                missing.getValue().stream().filter(user -> user.startsWith(prefix))
                    .forEach(user -> result.add(new UnresolvedInterface(TypeRef.of(user), missing.getKey())));
            }
        }
        return result;
    }
}
