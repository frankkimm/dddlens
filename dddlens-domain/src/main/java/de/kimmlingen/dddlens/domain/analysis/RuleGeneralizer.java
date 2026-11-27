package de.kimmlingen.dddlens.domain.analysis;

import de.kimmlingen.dddlens.domain.model.PackagePattern;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Condenses the role candidates of a profile into pattern rules and single assignments, so that the configuration
 * stays short and keeps working for types added later.
 *
 * <p>The steps are fixed and deterministic:
 * <ol>
 *   <li>Candidates whose details a rule cannot carry (identity, aggregate, projections …) become single
 *       assignments.</li>
 *   <li>The other candidates are grouped by their roles and the query flag.</li>
 *   <li>For each group, descriptions are formed from the features of its members: package pattern ({@code a.b..}),
 *       kind, ending of the simple name in CamelCase words and supertype, in any combination. A description is
 *       admissible if it matches at least two remaining members of the group and every other type it matches is
 *       exempt (role from the code, ignored package), a single assignment, or matched by a rule already accepted
 *       whose matches lie strictly inside. Types without candidate must not be matched.</li>
 *   <li>The best description of a group matches most members, then fewest other types, then has fewest
 *       constraints and the deepest package. Rules are accepted from the most specific to the most general; a rule
 *       inside another rule of other roles gets a higher priority (steps of 10).</li>
 *   <li>Members that no rule takes become single assignments.</li>
 * </ol>
 */
public final class RuleGeneralizer {

    private static final int PRIORITY_STEP = 10;

    /**
     * Condenses the candidates.
     *
     * @param facts      the types of the application
     * @param candidates the candidates of the profile
     * @param exempt     types a rule may match although they have no candidate (roles from the code, ignored
     *                   packages)
     * @return the rules and single assignments
     */
    public Generalization generalize(final TypeFacts facts, final Collection<RoleCandidate> candidates,
            final Collection<TypeRef> exempt) {
        Objects.requireNonNull(facts, "facts");
        return new Run(facts, candidates, Set.copyOf(exempt == null ? List.of() : exempt)).execute();
    }

    /**
     * Result of the condensing.
     *
     * @param rules   the rules, by section and identifier
     * @param classes the single assignments, by type
     */
    public record Generalization(List<RuleProposal> rules, List<ClassProposal> classes) {

        /**
         * Sorts the lists.
         *
         * @param rules   {@code null} becomes empty
         * @param classes {@code null} becomes empty
         */
        public Generalization {
            rules = rules == null ? List.of() : rules.stream().sorted(ConfigurationProposal.RULE_ORDER).toList();
            classes = classes == null ? List.of()
                : classes.stream().sorted(Comparator.comparing(ClassProposal::type)).toList();
        }
    }

    /** Roles and query flag that make up a group. */
    private record Key(List<Role> roles, boolean query) implements Comparable<Key> {

        @Override
        public int compareTo(final Key other) {
            return toString().compareTo(other.toString());
        }

        @Override
        public String toString() {
            return roles + (query ? " query" : "");
        }
    }

    /** A description of a set of types. */
    private record Description(String pattern, TypeKind kind, String suffix, TypeRef supertype) {

        int constraints() {
            return (kind == null ? 0 : 1) + (suffix == null ? 0 : 1) + (supertype == null ? 0 : 1);
        }

        int depth() {
            return pattern.split("\\.").length;
        }

        String sortKey() {
            return pattern + "|" + kind + "|" + suffix + "|" + supertype;
        }
    }

    /** An accepted rule before identifiers and priorities are given. */
    private record Accepted(Key key, Description description, SortedSet<TypeRef> matches,
            SortedSet<TypeRef> members) {
    }

    /** One run of the condensing with its working state. */
    private static final class Run {

        private final TypeFacts facts;
        private final Set<TypeRef> exempt;
        private final Map<TypeRef, RoleCandidate> byType = new TreeMap<>();
        private final SortedSet<TypeRef> singles = new TreeSet<>();
        private final SortedMap<Key, SortedSet<TypeRef>> remaining = new TreeMap<>();
        private final List<Accepted> accepted = new ArrayList<>();
        private final Map<Description, SortedSet<TypeRef>> matchCache = new HashMap<>();

        Run(final TypeFacts facts, final Collection<RoleCandidate> candidates, final Set<TypeRef> exempt) {
            this.facts = facts;
            this.exempt = exempt;
            for (final RoleCandidate candidate : candidates == null ? List.<RoleCandidate>of() : candidates) {
                byType.put(candidate.type(), candidate);
            }
        }

        Generalization execute() {
            final SortedMap<Key, SortedSet<TypeRef>> groups = new TreeMap<>();
            byType.values().forEach(candidate -> {
                if (candidate.needsSingleAssignment() || facts.relativePackage(candidate.type()).isEmpty()
                    || !facts.inBase(candidate.type()) || !facts.types().containsKey(candidate.type())) {
                    singles.add(candidate.type());
                } else {
                    groups.computeIfAbsent(key(candidate), key -> new TreeSet<>()).add(candidate.type());
                }
            });
            groups.forEach((key, members) -> {
                if (members.size() < 2) {
                    singles.addAll(members);
                } else {
                    remaining.put(key, new TreeSet<>(members));
                }
            });
            condense();
            // Members left over are single assignments; with them settled, a blocked group may still form a rule.
            final SortedMap<Key, SortedSet<TypeRef>> leftover = new TreeMap<>();
            remaining.forEach((key, members) -> {
                if (!members.isEmpty()) {
                    leftover.put(key, new TreeSet<>(members));
                    singles.addAll(members);
                }
            });
            if (!leftover.isEmpty()) {
                remaining.clear();
                remaining.putAll(leftover);
                condense();
                remaining.values().forEach(singles::addAll);
            }
            return result();
        }

        private void condense() {
            boolean progress = true;
            while (progress) {
                progress = false;
                final List<Accepted> proposals = new ArrayList<>();
                remaining.forEach((key, members) -> {
                    if (members.size() >= 2) {
                        best(key, members, false).ifPresent(proposals::add);
                    }
                });
                proposals.sort(Comparator.comparingInt((Accepted proposal) -> proposal.matches().size())
                    .thenComparing(proposal -> proposal.key().toString())
                    .thenComparing(proposal -> proposal.description().sortKey()));
                for (final Accepted proposal : proposals) {
                    if (remaining.get(proposal.key()).containsAll(proposal.members()) && admissible(proposal)) {
                        accept(proposal);
                        progress = true;
                    }
                }
                if (!progress) {
                    // No optimistic proposal fits yet: take the most specific description admissible right now.
                    final List<Accepted> strict = new ArrayList<>();
                    remaining.forEach((key, members) -> {
                        if (members.size() >= 2) {
                            best(key, members, true).ifPresent(strict::add);
                        }
                    });
                    strict.stream().min(Comparator.comparingInt((Accepted proposal) -> proposal.matches().size())
                        .thenComparing(proposal -> proposal.key().toString())
                        .thenComparing(proposal -> proposal.description().sortKey()))
                        .ifPresent(proposal -> accept(proposal));
                    progress = !strict.isEmpty();
                }
            }
        }

        private void accept(final Accepted proposal) {
            accepted.add(proposal);
            remaining.get(proposal.key()).removeAll(proposal.members());
            singles.removeAll(proposal.members());
        }

        /**
         * Finds the best description for the remaining members of a group. Optimistically, other candidates may be
         * matched if they could still get a rule of their own; strictly, every match must be settled already.
         */
        private java.util.Optional<Accepted> best(final Key key, final SortedSet<TypeRef> members,
                final boolean strict) {
            Accepted best = null;
            int bestForeign = 0;
            for (final Description general : descriptions(members)) {
                final SortedSet<TypeRef> generalOwn = new TreeSet<>(matches(general));
                generalOwn.retainAll(members);
                if (generalOwn.size() < 2) {
                    continue;
                }
                // Members of one kind get the kind in the rule, so that types of other kinds added later stay out.
                final Description description = withCommonKind(general, generalOwn);
                final SortedSet<TypeRef> matches = matches(description);
                final SortedSet<TypeRef> own = new TreeSet<>(matches);
                own.retainAll(members);
                final List<TypeRef> foreign = foreign(key, matches);
                if (foreign == null) {
                    continue;
                }
                final Accepted proposal = new Accepted(key, description, matches, own);
                if (strict && !admissible(proposal)) {
                    continue;
                }
                if (best == null || better(proposal, foreign.size(), best, bestForeign)) {
                    best = proposal;
                    bestForeign = foreign.size();
                }
            }
            return java.util.Optional.ofNullable(best);
        }

        private static boolean better(final Accepted proposal, final int foreign, final Accepted best,
                final int bestForeign) {
            if (proposal.members().size() != best.members().size()) {
                return proposal.members().size() > best.members().size();
            }
            if (foreign != bestForeign) {
                return foreign < bestForeign;
            }
            final Description a = proposal.description();
            final Description b = best.description();
            if (a.constraints() != b.constraints()) {
                return a.constraints() < b.constraints();
            }
            // With equally many constraints the kind is the plainest one, then the name ending, then the supertype.
            if ((a.kind() == null) != (b.kind() == null)) {
                return a.kind() != null;
            }
            if ((a.suffix() == null) != (b.suffix() == null)) {
                return a.suffix() != null;
            }
            if (a.depth() != b.depth()) {
                return a.depth() > b.depth();
            }
            final int suffixes = Integer.compare(a.suffix() == null ? 0 : a.suffix().length(),
                b.suffix() == null ? 0 : b.suffix().length());
            if (suffixes != 0) {
                return suffixes > 0;
            }
            return a.sortKey().compareTo(b.sortKey()) < 0;
        }

        /**
         * Types of other groups a description matches; {@code null} if it matches a type that must not get a role
         * from a rule (no candidate, not exempt).
         */
        private List<TypeRef> foreign(final Key key, final SortedSet<TypeRef> matches) {
            final List<TypeRef> foreign = new ArrayList<>();
            for (final TypeRef type : matches) {
                if (exempt.contains(type)) {
                    continue;
                }
                final RoleCandidate candidate = byType.get(type);
                if (candidate == null) {
                    return null;
                }
                if (!key(candidate).equals(key)) {
                    foreign.add(type);
                }
            }
            return foreign;
        }

        private boolean admissible(final Accepted proposal) {
            final List<TypeRef> foreign = foreign(proposal.key(), proposal.matches());
            if (foreign == null) {
                return false;
            }
            for (final TypeRef type : foreign) {
                final boolean inside = accepted.stream().anyMatch(rule -> rule.members().contains(type)
                    && proposal.matches().containsAll(rule.matches())
                    && !rule.matches().equals(proposal.matches()));
                if (!inside && !singles.contains(type)) {
                    return false;
                }
            }
            return true;
        }

        private Set<Description> descriptions(final SortedSet<TypeRef> members) {
            final Set<Description> result = new LinkedHashSet<>();
            for (final TypeRef member : members) {
                final TypeInfo info = facts.info(member);
                final List<String> patterns = patterns(facts.relativePackage(member));
                final List<TypeKind> kinds = new ArrayList<>();
                kinds.add(null);
                kinds.add(info.kind());
                final List<String> suffixes = new ArrayList<>();
                suffixes.add(null);
                suffixes.addAll(suffixes(member, byType.get(member).evidence()));
                final List<TypeRef> supertypes = new ArrayList<>();
                supertypes.add(null);
                facts.allSupertypes(member).stream().filter(type -> !type.qualifiedName().startsWith("java."))
                    .forEach(supertypes::add);
                for (final String pattern : patterns) {
                    for (final TypeKind kind : kinds) {
                        for (final String suffix : suffixes) {
                            for (final TypeRef supertype : supertypes) {
                                result.add(new Description(pattern, kind, suffix, supertype));
                            }
                        }
                    }
                }
            }
            return result;
        }

        private Description withCommonKind(final Description description, final SortedSet<TypeRef> own) {
            if (description.kind() != null) {
                return description;
            }
            final Set<TypeKind> kinds = own.stream().map(this::kindOf).collect(Collectors.toSet());
            return kinds.size() == 1 && !kinds.contains(null) ? new Description(description.pattern(),
                kinds.iterator().next(), description.suffix(), description.supertype()) : description;
        }

        private SortedSet<TypeRef> matches(final Description description) {
            return matchCache.computeIfAbsent(description, key -> {
                final PackagePattern pattern = PackagePattern.relativeTo(facts.basePackage(), key.pattern());
                final SortedSet<TypeRef> matches = new TreeSet<>();
                for (final TypeInfo info : facts.types().values()) {
                    if (pattern.matches(info.type().packageName())
                        && (key.kind() == null || key.kind() == info.kind())
                        && (key.suffix() == null || simpleName(info.type()).endsWith(key.suffix()))
                        && (key.supertype() == null || facts.allSupertypes(info.type()).contains(key.supertype()))) {
                        matches.add(info.type());
                    }
                }
                return matches;
            });
        }

        private Generalization result() {
            final List<Accepted> ordered = new ArrayList<>(accepted);
            ordered.sort(Comparator.comparingInt((Accepted rule) -> -rule.matches().size())
                .thenComparing(rule -> rule.key().toString()).thenComparing(rule -> rule.description().sortKey()));
            final Map<Accepted, Integer> priorities = new LinkedHashMap<>();
            for (final Accepted rule : ordered) {
                int priority = 0;
                for (final Map.Entry<Accepted, Integer> outer : priorities.entrySet()) {
                    final Accepted other = outer.getKey();
                    if (!other.key().equals(rule.key()) && other.matches().containsAll(rule.matches())
                        && !other.matches().equals(rule.matches())) {
                        priority = Math.max(priority, outer.getValue() + PRIORITY_STEP);
                    }
                }
                priorities.put(rule, priority);
            }
            final List<RuleProposal> rules = new ArrayList<>();
            priorities.forEach((rule, priority) -> rules.add(proposal(rule, priority)));
            rules.sort(ConfigurationProposal.RULE_ORDER.thenComparing(RuleProposal::packagePattern));
            final List<RuleProposal> named = uniqueIds(rules);
            final List<ClassProposal> classes = singles.stream()
                .map(type -> ClassProposal.of(byType.get(type), kindOf(type))).toList();
            return new Generalization(named, classes);
        }

        private RuleProposal proposal(final Accepted rule, final int priority) {
            final List<RoleCandidate> members = rule.members().stream().map(byType::get).toList();
            final Confidence confidence = members.stream().map(RoleCandidate::confidence)
                .reduce(Confidence.HIGH, Confidence::min);
            final Set<Evidence> shared = new LinkedHashSet<>(members.getFirst().evidence());
            members.forEach(member -> shared.retainAll(member.evidence()));
            final Description description = rule.description();
            return new RuleProposal(baseId(rule), description.pattern(), description.kind(), description.suffix(),
                description.supertype(), rule.key().roles(), rule.key().query(), priority, rule.matches(),
                List.copyOf(shared), confidence, null);
        }

        private static List<RuleProposal> uniqueIds(final List<RuleProposal> rules) {
            final Map<String, Integer> used = new HashMap<>();
            final List<RuleProposal> result = new ArrayList<>();
            for (final RuleProposal rule : rules) {
                final int count = used.merge(rule.id(), 1, Integer::sum);
                result.add(count == 1 ? rule : rule.withId(rule.id() + "-" + count));
            }
            return result;
        }

        private TypeKind kindOf(final TypeRef type) {
            final TypeInfo info = facts.info(type);
            return info == null ? null : info.kind();
        }

        private static Key key(final RoleCandidate candidate) {
            return new Key(candidate.roles(), candidate.details().query());
        }

        private static String baseId(final Accepted rule) {
            final List<Role> roles = rule.key().roles();
            if (roles.isEmpty()) {
                return "ignored";
            }
            final Description description = rule.description();
            return switch (roles.getFirst()) {
                case AGGREGATE_ROOT -> "aggregates";
                case ENTITY -> "entities";
                case VALUE_OBJECT -> "values";
                case IDENTITY -> "identities";
                case DOMAIN_EVENT -> "events";
                case REPOSITORY -> "repositories";
                case DOMAIN_SERVICE -> "domain-services";
                case APPLICATION_SERVICE -> description.kind() == TypeKind.INTERFACE
                    || roles.contains(Role.PRIMARY_PORT) ? "use-cases"
                    : description.suffix() != null ? plural(description.suffix()) : "application-services";
                case DOMAIN_COMMAND -> rule.key().query() ? "queries" : "commands";
                case READ_MODEL -> "read-models";
                case QUERY_HANDLER -> "query-handlers";
                case OUTBOUND_SERVICE, PORT, SECONDARY_PORT -> "outbound-ports";
                case APPLICATION_MODEL -> "application-models";
                case PRIMARY_PORT -> "use-cases";
                case PRIMARY_ADAPTER -> "primary-adapters";
                case SECONDARY_ADAPTER -> "secondary-adapters";
            };
        }

        private static String plural(final String suffix) {
            final String kebab = words(suffix).stream().map(word -> word.toLowerCase(Locale.ROOT))
                .collect(Collectors.joining("-"));
            return kebab.endsWith("s") ? kebab : kebab + "s";
        }
    }

    /**
     * Package patterns that cover a package: each of its ancestors and itself with an open end, e.g.
     * {@code application..}, {@code application.port..}, {@code application.port.in..}.
     *
     * @param relativePackage package relative to the base package
     * @return the patterns, most general first
     */
    static List<String> patterns(final String relativePackage) {
        final List<String> patterns = new ArrayList<>();
        if (relativePackage.isEmpty()) {
            return patterns;
        }
        final String[] segments = relativePackage.split("\\.");
        for (int i = 1; i <= segments.length; i++) {
            patterns.add(String.join(".", java.util.Arrays.copyOfRange(segments, 0, i)) + "..");
        }
        return patterns;
    }

    /**
     * Name endings a rule may use for a type: its last CamelCase word unless that is the whole name, and the endings
     * the profile named as signs, e.g. {@code Case} and {@code UseCase} for {@code PlaceOrderUseCase} with the sign
     * {@code UseCase}.
     *
     * @param type     the type
     * @param evidence the signs of its candidate
     * @return the endings, shortest first
     */
    static List<String> suffixes(final TypeRef type, final List<Evidence> evidence) {
        final String simple = simpleName(type);
        final List<String> words = words(simple);
        final SortedSet<String> suffixes = new TreeSet<>(Comparator.comparingInt(String::length)
            .thenComparing(Comparator.naturalOrder()));
        if (words.size() > 1) {
            suffixes.add(words.getLast());
        }
        evidence.stream().filter(sign -> sign.kind() == EvidenceKind.NAME_SUFFIX).map(Evidence::value)
            .filter(suffix -> simple.endsWith(suffix) && !simple.equals(suffix)).forEach(suffixes::add);
        return List.copyOf(suffixes);
    }

    private static List<String> words(final String name) {
        final List<String> words = new ArrayList<>();
        final java.util.regex.Matcher matcher = java.util.regex.Pattern
            .compile("[A-Z]+(?![a-z])|[A-Z]?[a-z0-9]+|[0-9]+").matcher(name);
        while (matcher.find()) {
            words.add(matcher.group());
        }
        return words;
    }

    private static String simpleName(final TypeRef type) {
        final String simple = type.simpleName();
        return simple.substring(simple.lastIndexOf('.') + 1);
    }
}
