package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import de.kimmlingen.dddlens.adapter.out.java.api.JavaTechnology;
import de.kimmlingen.dddlens.application.adaptermodel.model.AdapterCode;
import de.kimmlingen.dddlens.application.adaptermodel.port.out.AdapterCodePort;
import de.kimmlingen.dddlens.application.diagrams.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.bytebuddy.description.type.TypeDescription;

/**
 * Opens the code of the outbound adapters from the class files of the analysed entries and the class path.
 */
public class AdapterCodeAdapter implements AdapterCodePort {

    private final List<JavaTechnology> technologies;

    /**
     * Creates the adapter with all technologies shipped with dddlens.
     */
    public AdapterCodeAdapter() {
        this(JavaTechnologies.shipped());
    }

    /**
     * Creates the adapter with the technologies of a run.
     *
     * @param technologies the enabled technologies, in the order of their identifiers
     */
    public AdapterCodeAdapter(final List<JavaTechnology> technologies) {
        this.technologies = List.copyOf(technologies);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public AdapterCode open(final RenderingEnvironment environment) {
        final DddlensConfiguration configuration = environment.configuration();
        final DddlensConfiguration.AdaptersConfig adapters = configuration.adapters();
        final String base = configuration.basePackage();
        final PackagePattern adapterPackage = adapters == null || adapters.outPackage() == null ? null
            : PackagePattern.relativeTo(base, adapters.outPackage());
        final CodeTypes code = new CodeTypes(environment.input(), base, CodeTypes.outside(configuration));
        return new ClassFileAdapterCode(code, adapterPackage, new JavaTechnologies(technologies, code,
            new CallSiteCache(code), base, environment.input().analysisEntries()));
    }

    /**
     * Adapter code backed by class files.
     */
    private static final class ClassFileAdapterCode implements AdapterCode {

        private final CodeTypes code;

        private final PackagePattern adapterPackage;

        private final JavaTechnologies technologies;

        ClassFileAdapterCode(final CodeTypes code, final PackagePattern adapterPackage,
                final JavaTechnologies technologies) {
            this.technologies = technologies;
            this.code = code;
            this.adapterPackage = adapterPackage;
        }

        @Override
        public List<TypeRef> adapters(final TypeRef port) {
            if (adapterPackage == null) {
                return List.of();
            }
            return code.types().values().stream()
                .filter(type -> adapterPackage.matches(AdapterTypes.packageName(type)) && !type.isInterface()
                    && !type.isAbstract())
                .filter(type -> code.allSupertypes(type).contains(port.qualifiedName()))
                .map(type -> TypeRef.of(type.getName()))
                .toList();
        }

        @Override
        public List<Step> steps(final TypeRef adapter, final String method, final int parameterCount) {
            final List<Step> steps = new ArrayList<>();
            code.classFile(adapter.qualifiedName()).ifPresent(classFile -> {
                for (final AdapterCallReader.Call call : AdapterCallReader.calls(classFile, method, parameterCount)) {
                    step(call).ifPresent(steps::add);
                }
            });
            return steps;
        }

        /**
         * Returns the participant of a call from an adapter: own repositories and helpers of the adapter, the
         * {@code EntityManager} and executing update queries. Mappers, entities, records, inner classes, getters and all
         * other calls are left out.
         */
        private Optional<Step> step(final AdapterCallReader.Call call) {
            final String owner = call.owner();
            final String method = call.method();
            final Optional<String> database = technologies.databaseCall(owner, method);
            if (database.isPresent()) {
                return Optional.of(new Step(database.get(), "EntityManager", "EntityManager", method));
            }
            final Optional<TypeDescription> type = code.find(owner);
            if (type.isEmpty() || adapterPackage == null || !adapterPackage.matches(packageName(owner))
                || owner.contains("$") || owner.endsWith("Mapper") || owner.endsWith("MapperImpl")
                || method.matches("(get|is)[A-Z].*") || type.get().isRecord()
                || technologies.entity(type.get()).isPresent()) {
                return Optional.empty();
            }
            final boolean repository = owner.endsWith("Repository") || technologies.repository(type.get());
            final boolean restClient = technologies.restClient(type.get());
            return Optional.of(new Step(owner, type.get().getSimpleName(),
                restClient ? "RestClient" : repository ? "JpaRepository" : "Adapter", method));
        }

        private static String packageName(final String typeName) {
            final int dot = typeName.lastIndexOf('.');
            return dot < 0 ? "" : typeName.substring(0, dot);
        }

        @Override
        public List<Call> calls(final TypeRef type, final String method, final int parameterCount) {
            final List<Call> calls = new ArrayList<>();
            code.classFile(type.qualifiedName()).ifPresent(classFile -> {
                for (final AdapterCallReader.Call call : AdapterCallReader.calls(classFile, method, parameterCount)) {
                    calls.add(new Call(TypeRef.of(call.owner()), call.method()));
                }
            });
            return calls;
        }

        @Override
        public List<Call> ownMethods(final TypeRef type, final String method, final int parameterCount) {
            final List<Call> calls = new ArrayList<>();
            code.classFile(type.qualifiedName()).ifPresent(classFile -> {
                for (final AdapterCallReader.Call call : AdapterCallReader.ownMethods(classFile, method,
                    parameterCount)) {
                    calls.add(new Call(TypeRef.of(call.owner()), call.method()));
                }
            });
            return calls;
        }

        @Override
        public void close() {
            code.close();
        }
    }
}
