package de.kimmlingen.dddlens.adapter.out.bytecode.adaptermodel;

import de.kimmlingen.dddlens.application.model.AdapterCode;
import de.kimmlingen.dddlens.application.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.model.RenderingEnvironment;
import de.kimmlingen.dddlens.application.port.out.AdapterCodePort;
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
        return new ClassFileAdapterCode(new CodeTypes(environment.input(), base), adapterPackage);
    }

    /**
     * Adapter code backed by class files.
     */
    private static final class ClassFileAdapterCode implements AdapterCode {

        private static final String ENTITY_MANAGER = "jakarta.persistence.EntityManager";

        private static final String REST_CLIENT = "org.eclipse.microprofile.rest.client.inject.RegisterRestClient";

        private static final Set<String> QUERY_TYPES = Set.of("jakarta.persistence.Query",
            "jakarta.persistence.TypedQuery");

        private static final Set<String> PANACHE_REPOSITORIES = Set.of(
            "io.quarkus.hibernate.orm.panache.PanacheRepositoryBase",
            "io.quarkus.hibernate.orm.panache.PanacheRepository");

        private final CodeTypes code;

        private final PackagePattern adapterPackage;

        ClassFileAdapterCode(final CodeTypes code, final PackagePattern adapterPackage) {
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
            if (ENTITY_MANAGER.equals(owner) && !method.startsWith("get")
                || QUERY_TYPES.contains(owner) && "executeUpdate".equals(method)) {
                return Optional.of(new Step(ENTITY_MANAGER, "EntityManager", "EntityManager", method));
            }
            final Optional<TypeDescription> type = code.find(owner);
            if (type.isEmpty() || adapterPackage == null || !adapterPackage.matches(packageName(owner))
                || owner.contains("$") || owner.endsWith("Mapper") || owner.endsWith("MapperImpl")
                || method.matches("(get|is)[A-Z].*") || type.get().isRecord()
                || AdapterTypes.annotation(type.get(), "jakarta.persistence.Entity").isPresent()) {
                return Optional.empty();
            }
            final boolean repository = owner.endsWith("Repository") || code.allSupertypes(type.get()).stream()
                .anyMatch(PANACHE_REPOSITORIES::contains);
            final boolean restClient = AdapterTypes.annotation(type.get(), REST_CLIENT).isPresent();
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
        public void close() {
            code.close();
        }
    }
}
