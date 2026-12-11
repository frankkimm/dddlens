package de.kimmlingen.dddlens.adapter.out.yaml;

import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.application.rolemodel.model.RoleSourceResult;
import de.kimmlingen.dddlens.application.rolemodel.model.SourceContext;
import de.kimmlingen.dddlens.application.rolemodel.model.TypeInventory;
import de.kimmlingen.dddlens.application.rolemodel.port.out.RoleSourcePort;
import de.kimmlingen.dddlens.domain.finding.Finding;
import de.kimmlingen.dddlens.domain.finding.FindingCategory;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.Scope;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import de.kimmlingen.dddlens.domain.role.RoleAssignment;
import de.kimmlingen.dddlens.domain.role.RoleDetails;
import de.kimmlingen.dddlens.domain.role.RoleSource;
import de.kimmlingen.dddlens.domain.role.RoleSourceKind;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Contributes role assignments from the single assignments ({@code classes}) and pattern rules ({@code rules}) of the
 * configuration. Entries that match no type are reported as orphans. A rule with role {@code IGNORE} exempts its types
 * from the unassigned check and suppresses roles of rules with lower priority.
 */
public class YamlRoleSourceAdapter implements RoleSourcePort {

    /**
     * {@inheritDoc}.
     */
    @Override
    public RoleSourceKind kind() {
        return RoleSourceKind.YAML_CLASS;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public RoleSourceResult contribute(final SourceContext context) {
        final DddlensConfiguration configuration = context.configuration();
        final TypeInventory inventory = context.inventory();
        final Scope scope = configuration.toScope(inventory.refs());
        final List<RoleAssignment> assignments = new ArrayList<>();
        final List<Finding> findings = new ArrayList<>();
        final Set<TypeRef> ignored = new HashSet<>();
        final Map<TypeRef, Integer> ignoredUpTo = new HashMap<>();

        for (final var entry : configuration.classes()) {
            if (entry.ignore()) {
                continue;
            }
            final TypeRef type = configuration.resolveType(entry.className(), inventory.refs());
            final String ref = "classes[" + entry.className() + "]";
            if (!inventory.types().containsKey(type)) {
                findings.add(Finding.of(FindingCategory.ORPHAN_CONFIG_ENTRY, null, ref));
                continue;
            }
            final RoleDetails details = details(entry, configuration, inventory.refs());
            entry.roles().forEach(role -> assignments.add(
                new RoleAssignment(type, role, details, RoleSource.of(RoleSourceKind.YAML_CLASS, ref))));
        }

        for (final var rule : configuration.rules()) {
            final PackagePattern pattern = PackagePattern.relativeTo(configuration.basePackage(), rule.pattern());
            final TypeRef supertype = rule.supertype() == null ? null
                : configuration.resolveType(rule.supertype(), inventory.refs());
            final List<TypeInfo> matches = inventory.types().values().stream()
                .filter(info -> !scope.isIgnored(info.type()))
                .filter(info -> pattern.matches(info.type().packageName()))
                .filter(info -> rule.kind() == null || rule.kind() == info.kind())
                .filter(info -> rule.nameSuffix() == null || simpleName(info.type()).endsWith(rule.nameSuffix()))
                .filter(info -> supertype == null || allSupertypes(info, inventory).contains(supertype))
                .toList();
            if (matches.isEmpty()) {
                findings.add(Finding.of(FindingCategory.ORPHAN_CONFIG_ENTRY, null, "rule " + rule.id()));
            }
            if (rule.ignore()) {
                matches.forEach(match -> {
                    ignored.add(match.type());
                    ignoredUpTo.merge(match.type(), rule.priority(), Math::max);
                });
            }
            final RoleSource source = new RoleSource(RoleSourceKind.YAML_RULE, rule.id(), rule.priority());
            final RoleDetails details = rule.query()
                ? new RoleDetails(null, null, null, null, null, true, null, null, null, null)
                : RoleDetails.none();
            for (final TypeInfo match : matches) {
                for (final Role role : rule.roles()) {
                    assignments.add(new RoleAssignment(match.type(), role, details, source));
                }
            }
        }
        // An ignoring rule suppresses the roles of rules with lower priority; rules with higher priority win.
        assignments.removeIf(assignment -> assignment.source().kind() == RoleSourceKind.YAML_RULE
            && ignoredUpTo.containsKey(assignment.type())
            && assignment.source().priority() < ignoredUpTo.get(assignment.type()));
        return new RoleSourceResult(assignments, findings, ignored);
    }

    private static RoleDetails details(final DddlensConfiguration.ClassConfig entry,
            final DddlensConfiguration configuration, final Collection<TypeRef> known) {
        return new RoleDetails(entry.identity(),
            resolve(entry.identityOf(), configuration, known),
            resolve(entry.valueType(), configuration, known),
            resolve(entry.aggregate(), configuration, known),
            resolve(entry.readModel(), configuration, known),
            entry.query(),
            resolveAll(entry.projectionOf(), configuration, known),
            resolveAll(entry.readsFrom(), configuration, known),
            resolveAll(entry.writesTo(), configuration, known),
            null);
    }

    private static TypeRef resolve(final String name, final DddlensConfiguration configuration,
            final Collection<TypeRef> known) {
        return name == null ? null : configuration.resolveType(name, known);
    }

    private static TreeSet<TypeRef> resolveAll(final List<String> names, final DddlensConfiguration configuration,
            final Collection<TypeRef> known) {
        final TreeSet<TypeRef> types = new TreeSet<>();
        names.forEach(name -> types.add(configuration.resolveType(name, known)));
        return types;
    }

    private static String simpleName(final TypeRef type) {
        final String simple = type.simpleName();
        return simple.substring(simple.lastIndexOf('.') + 1);
    }

    private static Set<TypeRef> allSupertypes(final TypeInfo info, final TypeInventory inventory) {
        final Set<TypeRef> result = new HashSet<>();
        final ArrayDeque<TypeRef> queue = new ArrayDeque<>(info.supertypes());
        while (!queue.isEmpty()) {
            final TypeRef next = queue.poll();
            if (result.add(next) && inventory.types().containsKey(next)) {
                queue.addAll(inventory.types().get(next).supertypes());
            }
        }
        return result;
    }
}
