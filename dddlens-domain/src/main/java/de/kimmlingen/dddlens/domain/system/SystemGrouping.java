package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.catalog.Catalog;
import de.kimmlingen.dddlens.domain.catalog.CatalogEntry;
import de.kimmlingen.dddlens.domain.system.SystemFinding.Category;
import de.kimmlingen.dddlens.domain.workspace.Application;
import de.kimmlingen.dddlens.domain.workspace.Frontend;
import de.kimmlingen.dddlens.domain.workspace.Workspace;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Assigns the applications, frontends and external systems of the overview to the systems they belong to: the
 * system the workspace names, else the product system of the component of the same name in the catalogue. Each
 * system gets a color of the palette in the order of the names, and its title from its entry in the catalogue.
 */
public final class SystemGrouping {

    /**
     * Adds the systems and the findings about them to a system overview.
     *
     * @param system    the overview, with its catalogue
     * @param workspace the workspace
     * @return the overview with its systems; unchanged if no box belongs to a system
     */
    public SystemModel apply(final SystemModel system, final Workspace workspace) {
        final Catalog catalog = system.catalog();
        final Map<MemberRef, String> chosen = new TreeMap<>();
        final Map<String, Boolean> fromWorkspace = new TreeMap<>();
        final List<SystemFinding> findings = new ArrayList<>();
        final Map<String, ExternalSystem> externals = new LinkedHashMap<>();
        workspace.externalSystems().forEach(external -> externals.put(external.name(), external));
        for (final SystemParticipant participant : system.participants()) {
            if (participant instanceof SystemParticipant.ApplicationParticipant application) {
                final Optional<Application> declared = workspace.applications().stream()
                    .filter(candidate -> candidate.name().equals(application.name())).findFirst();
                choose(MemberRef.application(application.name()), declared.map(Application::system).orElse(null),
                    catalog.component(application.name()).map(CatalogEntry::system).orElse(null), chosen,
                    fromWorkspace, findings);
            } else if (participant instanceof SystemParticipant.ExternalParticipant external) {
                final ExternalSystem declared = externals.get(external.name());
                choose(MemberRef.external(external.name()), declared == null ? external.system().system()
                    : declared.system(), component(catalog, external.name()), chosen, fromWorkspace, findings);
            }
        }
        for (final Frontend frontend : workspace.frontends()) {
            choose(MemberRef.frontend(frontend.name()), frontend.system(), component(catalog, frontend.name()),
                chosen, fromWorkspace, findings);
        }
        if (chosen.isEmpty()) {
            return findings.isEmpty() ? system : system.withGroups(SystemGroups.NONE, findings);
        }
        final List<String> names = new ArrayList<>(new TreeSet<>(chosen.values()));
        final Map<String, SystemMembership> systems = new LinkedHashMap<>();
        for (int position = 0; position < names.size(); position++) {
            final String name = names.get(position);
            systems.put(name, new SystemMembership(name, catalog.systemTitle(name), fromWorkspace.get(name)
                ? SystemMembership.Origin.WORKSPACE : SystemMembership.Origin.CATALOG, SystemColor.at(position)));
        }
        if (names.size() > SystemColor.PALETTE.size()) {
            findings.add(SystemFinding.of(Category.SYSTEM_COLORS_REPEATED, "", String.join(", ",
                names.subList(SystemColor.PALETTE.size(), names.size())), names.size() + " systems share "
                    + SystemColor.PALETTE.size() + " colors: " + repeated(names) + " have the same color; the"
                    + " legend names each system with its color"));
        }
        final Map<MemberRef, SystemMembership> memberships = new TreeMap<>();
        chosen.forEach((member, name) -> memberships.put(member, systems.get(name)));
        final boolean strict = workspace.system() != null && workspace.system().strict();
        // a frontend can be a box of its own and an external system of the same name: one finding for both
        return system.withGroups(new SystemGroups(List.copyOf(systems.values()), memberships), findings.stream()
            .distinct().map(finding -> finding.inMode(strict)).toList());
    }

    /** The system a box belongs to: the one the workspace names, else that of the catalogue. */
    private static void choose(final MemberRef member, final String declared, final String catalogued,
            final Map<MemberRef, String> chosen, final Map<String, Boolean> fromWorkspace,
            final List<SystemFinding> findings) {
        final String fromCatalog = catalogued == null || catalogued.isBlank() ? null : catalogued.strip();
        if (declared != null) {
            chosen.put(member, declared);
            fromWorkspace.put(declared, true);
            if (fromCatalog != null && !fromCatalog.equals(declared)) {
                findings.add(SystemFinding.of(Category.SYSTEM_DIFFERS_FROM_CATALOG, member.kind()
                    == MemberRef.Kind.APPLICATION ? member.name() : "", member.name(), member.name()
                        + " belongs to the system " + declared + " in the workspace, its component in the catalogue"
                        + " to " + fromCatalog + "; the workspace wins, align the two"));
            }
        } else if (fromCatalog != null) {
            chosen.put(member, fromCatalog);
            fromWorkspace.putIfAbsent(fromCatalog, false);
        }
    }

    /** The product system of the component entry of the same name, if any. */
    private static String component(final Catalog catalog, final String name) {
        return catalog.entry(CatalogEntry.Kind.COMPONENT, name).map(CatalogEntry::system).orElse(null);
    }

    /** The groups of systems with the same color, e.g. {@code a and i}. */
    private static String repeated(final List<String> names) {
        final List<String> groups = new ArrayList<>();
        final int size = SystemColor.PALETTE.size();
        for (int index = 0; index < size && index + size < names.size(); index++) {
            final List<String> same = new ArrayList<>();
            for (int position = index; position < names.size(); position += size) {
                same.add(names.get(position));
            }
            groups.add(String.join(" and ", same));
        }
        return String.join("; ", groups);
    }
}
