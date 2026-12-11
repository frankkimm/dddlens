package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Turns the configuration of a file into the configuration of a run: the conventions that hold add what the file
 * does not say. Every added entry is noted with its convention, so that the effective configuration can be shown.
 */
public final class ConventionService {

    /** Names of packages that hold technical types in most applications. */
    public static final List<String> TECHNICAL_PACKAGES = List.of("mapper", "error", "security", "logging", "util",
        "utils", "config", "problem", "securitylogging", "multitenancy", "qualifier");

    private static final String IGNORE_PACKAGES = "scope.ignorePackages";

    private final TechnologyHints hints;

    /**
     * Creates the service.
     *
     * @param hints what the technologies of the run name, e.g. their technical packages
     */
    public ConventionService(final TechnologyHints hints) {
        this.hints = Objects.requireNonNull(hints, "hints");
    }

    /**
     * The configuration of a run and what the conventions added to it.
     *
     * @param configuration the configuration with the additions of the conventions
     * @param entries       the additions, each with its convention
     */
    public record Effective(DddlensConfiguration configuration, List<ConventionEntry> entries) {

        /**
         * Copies the list.
         *
         * @param configuration the configuration; not {@code null}
         * @param entries       the additions; {@code null} becomes empty
         */
        public Effective {
            Objects.requireNonNull(configuration, "configuration");
            entries = entries == null ? List.of() : List.copyOf(entries);
        }
    }

    /**
     * Applies the conventions that hold.
     *
     * @param configuration the configuration of the file
     * @param known         the types of the application; a technical package that holds none of them is not added
     * @return the configuration of the run
     */
    public Effective apply(final DddlensConfiguration configuration, final Collection<TypeRef> known) {
        final List<ConventionEntry> entries = new ArrayList<>();
        DddlensConfiguration effective = configuration;
        if (configuration.conventions().holds(Convention.TECHNICAL_PACKAGES)) {
            effective = technicalPackages(effective, known, entries);
        }
        if (configuration.conventions().holds(Convention.PARTITION_PACKAGES)) {
            effective = partitionPackages(effective, entries);
        }
        return new Effective(effective, entries);
    }

    /**
     * Ignores the usual technical packages and those the technologies name that hold types of the application,
     * except a declared part of the same name.
     */
    private DddlensConfiguration technicalPackages(final DddlensConfiguration configuration,
            final Collection<TypeRef> known,
            final List<ConventionEntry> entries) {
        final Set<String> names = new LinkedHashSet<>(TECHNICAL_PACKAGES);
        names.addAll(hints.technicalPackages());
        final Set<String> parts = new LinkedHashSet<>();
        configuration.partitions().entries().forEach(part -> parts.add(segment(part.name())));
        final List<String> ignored = new ArrayList<>(configuration.scope().ignorePackages());
        final String base = configuration.basePackage();
        for (final String name : names) {
            if (parts.contains(name)) {
                continue;
            }
            // the concrete packages, e.g. adapter.in.web.problem.., so that every consumer of the scope can use
            // them, also those that need a package name instead of a pattern
            final Set<String> found = new TreeSet<>();
            known.forEach(type -> technicalPackage(type.packageName(), name).ifPresent(found::add));
            for (final String packageName : found) {
                final boolean below = found.stream().anyMatch(other -> packageName.startsWith(other + "."));
                final boolean covered = ignored.stream()
                    .anyMatch(pattern -> PackagePattern.relativeTo(base, pattern).matches(packageName));
                if (!below && !covered) {
                    final String pattern = relative(base, packageName) + "..";
                    ignored.add(pattern);
                    entries.add(new ConventionEntry(Convention.TECHNICAL_PACKAGES, IGNORE_PACKAGES, pattern));
                }
            }
        }
        if (entries.isEmpty()) {
            return configuration;
        }
        final DddlensConfiguration.ScopeConfig scope = configuration.scope();
        return configuration.withScope(new DddlensConfiguration.ScopeConfig(scope.packages(), ignored,
            scope.ignoreClasses()));
    }

    /** The package up to the first segment with the given name, e.g. {@code a.b.problem} of {@code a.b.problem.x}. */
    private static Optional<String> technicalPackage(final String packageName, final String name) {
        final String[] segments = packageName.split("\\.");
        for (int index = 0; index < segments.length; index++) {
            if (segments[index].equals(name)) {
                return Optional.of(String.join(".", Arrays.copyOfRange(segments, 0, index + 1)));
            }
        }
        return Optional.empty();
    }

    /** A package relative to the base package, as the file writes it. */
    private static String relative(final String base, final String packageName) {
        return base == null || base.isEmpty() || !packageName.startsWith(base + ".") ? packageName
            : packageName.substring(base.length() + 1);
    }

    /**
     * Gives every declared part without packages, aggregates, classes and modules the package of its name, in both
     * forms: before the layer ({@code application.rolemodel.port.in}) and after it
     * ({@code application.port.in.rolemodel}).
     */
    private static DddlensConfiguration partitionPackages(final DddlensConfiguration configuration,
            final List<ConventionEntry> entries) {
        final PartitionsConfig partitions = configuration.partitions();
        final List<PartitionsConfig.PartitionConfig> parts = new ArrayList<>();
        boolean changed = false;
        for (final PartitionsConfig.PartitionConfig part : partitions.entries()) {
            if (part.packages().isEmpty() && part.aggregates().isEmpty() && part.classes().isEmpty()
                && part.modules().isEmpty()) {
                final String pattern = ".." + segment(part.name()) + "..";
                parts.add(new PartitionsConfig.PartitionConfig(part.name(), part.description(), part.common(),
                    part.abbreviation(), part.classification(), List.of(pattern), part.aggregates(), part.classes(),
                    part.modules(), part.location()));
                entries.add(new ConventionEntry(Convention.PARTITION_PACKAGES, "partitions." + part.name()
                    + ".packages", pattern));
                changed = true;
            } else {
                parts.add(part);
            }
        }
        return changed ? configuration.withPartitions(new PartitionsConfig(partitions.kind(), parts,
            partitions.relations(), partitions.concepts(), partitions.perPartition())) : configuration;
    }

    /**
     * Turns the name of a part into the name of its package: lower case without blanks, hyphens and underscores.
     *
     * @param name the name of the part, e.g. {@code Role model}
     * @return the name of the package, e.g. {@code rolemodel}
     */
    public static String segment(final String name) {
        return name.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", "");
    }
}
