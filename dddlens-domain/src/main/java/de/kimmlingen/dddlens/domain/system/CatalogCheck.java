package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.deployment.DeploymentModel;
import de.kimmlingen.dddlens.domain.deployment.ImageRef;
import de.kimmlingen.dddlens.domain.deployment.Resource;
import de.kimmlingen.dddlens.domain.deployment.ResourceConcept;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Compares the interfaces the software catalogue names for an application ({@code providesApis},
 * {@code consumesApis}) with those of its code, in both directions. Names match without regard to case, separators and
 * the endings {@code Api}, {@code Client}, {@code RestClient}, {@code Rest}, {@code Service} and a plural {@code s},
 * so that {@code payments-api} is the interface {@code PaymentApi}. Offered are the interfaces of the code and the
 * descriptions the workspace lists for the application; used are its clients, the interfaces they reach and the
 * descriptions of the participants they call. The code is compared with the catalogue only in the direction the
 * catalogue names at least one interface for, so a catalogue that keeps no interfaces adds no findings.
 */
public final class CatalogCheck {

    private static final List<String> ENDINGS = List.of("restclient", "client", "rest", "api", "service");

    private CatalogCheck() {
    }

    /**
     * Compares the catalogue of a system with the code of its analysed applications.
     *
     * @param system the system with its catalogue
     * @return the findings, in order of the applications
     */
    public static List<SystemFinding> check(final SystemModel system) {
        final List<SystemFinding> findings = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (!(participant instanceof SystemParticipant.ApplicationParticipant application)
                || application.failure() != null) {
                continue;
            }
            final Optional<CatalogEntry> component = system.catalog().component(application.name());
            if (component.isEmpty()) {
                continue;
            }
            final Map<String, String> offered = new LinkedHashMap<>();
            application.offered().forEach(interfaceOf -> offered.putIfAbsent(key(interfaceOf.type().simpleName()),
                interfaceOf.type().simpleName()));
            // a description the application names under consumesApis is one it uses, not one it offers
            system.contracts().provided(application.name()).forEach(specification -> offered.putIfAbsent(
                key(specification.name()), specification.name()));
            final Map<String, String> used = new LinkedHashMap<>();
            application.clients().forEach(client -> used.putIfAbsent(key(client.client().simpleName()),
                client.client().simpleName()));
            for (final InterfaceRelation relation : system.interfaceRelations()) {
                if (relation.from().participant().equals(application.name())) {
                    Optional.ofNullable(relation.to().type()).map(TypeRef::simpleName)
                        .ifPresent(name -> used.putIfAbsent(key(name), name));
                    specifications(system, relation.to().participant()).forEach(name -> used.putIfAbsent(key(name),
                        name));
                }
            }
            compare(application.name(), component.get().provides(), offered, "provides", "offers", findings);
            compare(application.name(), component.get().consumes(), used, "consumes", "uses", findings);
        }
        images(system, findings);
        return findings;
    }

    /** Images the catalogue names for a component that no delivered workload runs; only with deliveries. */
    private static void images(final SystemModel system, final List<SystemFinding> findings) {
        final DeploymentModel deployment = system.deployment();
        if (deployment.deliveries().isEmpty()) {
            return;
        }
        final List<ImageRef> running = deployment.deliveries().stream().flatMap(delivery -> delivery.resources()
            .stream()).map(Resource::concept).filter(ResourceConcept.Workload.class::isInstance)
            .map(concept -> ((ResourceConcept.Workload) concept).image()).filter(Objects::nonNull).toList();
        new TreeSet<>(system.catalog().applications().keySet()).forEach(application -> system.catalog()
            .component(application)
            .ifPresent(component -> component.assignment().images().stream()
                .filter(image -> running.stream().noneMatch(workload -> workload.matches(image)))
                .forEach(image -> findings.add(SystemFinding.of(
                    SystemFinding.Category.CATALOG_IMAGE_WITHOUT_WORKLOAD, application, image,
                    "The catalogue names the image " + image + " for " + application
                        + ", but no delivered workload runs it")))));
    }

    private static void compare(final String application, final List<String> named, final Map<String, String> code,
            final String catalogVerb, final String codeVerb, final List<SystemFinding> findings) {
        final Set<String> keys = new TreeSet<>();
        for (final String name : named) {
            keys.add(key(name));
            if (!code.containsKey(key(name))) {
                findings.add(SystemFinding.of(SystemFinding.Category.CATALOG_API_NOT_IN_CODE, application, name,
                    "The catalogue says " + application + " " + catalogVerb + " the interface " + name
                        + ", but its code " + codeVerb + " no interface of that name"));
            }
        }
        if (named.isEmpty()) {
            return;
        }
        code.forEach((key, name) -> {
            if (!keys.contains(key)) {
                findings.add(SystemFinding.of(SystemFinding.Category.CODE_API_NOT_IN_CATALOG, application, name,
                    "The code of " + application + " " + codeVerb + " the interface " + name
                        + ", but its entry in the catalogue does not name it under " + catalogVerb + "Apis"));
            }
        });
    }

    private static List<String> specifications(final SystemModel system, final String application) {
        return system.contracts().specifications().getOrDefault(application, List.of()).stream()
            .map(ApiSpecification::name).toList();
    }

    /**
     * The key a name of an interface is compared by.
     *
     * @param name the name, e.g. {@code payments-api} or {@code PaymentRestClient}
     * @return e.g. {@code payment}
     */
    static String key(final String name) {
        String key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        for (final String ending : ENDINGS) {
            if (key.length() > ending.length() && key.endsWith(ending)) {
                key = key.substring(0, key.length() - ending.length());
                break;
            }
        }
        return key.length() > 1 && key.endsWith("s") ? key.substring(0, key.length() - 1) : key;
    }
}
