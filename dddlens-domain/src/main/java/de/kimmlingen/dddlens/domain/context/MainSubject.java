package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.context.PartitionAssignment.Basis;
import de.kimmlingen.dddlens.domain.model.ArchitectureModel;
import de.kimmlingen.dddlens.domain.model.MethodInfo;
import de.kimmlingen.dddlens.domain.model.TypeInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.role.Role;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Settles a type that uses types of several parts by its main subject (part of the convention
 * {@code partitionDerivation}): first by what it returns, the part all its returned types belong to; then by its name,
 * the part whose aggregate or name its name starts with, after a leading verb such as {@code Find}. Only the parts the
 * type is a candidate of count; a tie settles nothing, and the type stays ambiguous.
 */
final class MainSubject {

    private static final List<String> VERBS = List.of("Find", "Get", "Set", "Create", "Update", "Delete", "Remove",
        "Search", "Load", "Read", "List", "Save", "Add", "Assign", "Activate", "Deactivate", "Approve", "Reject",
        "Submit", "Calculate", "Resolve", "Query", "Fetch", "Count", "Exists", "Check", "Validate");

    private static final List<String> PLURALS = List.of("en", "er", "n", "e", "s");

    private static final Pattern TYPE_SEPARATORS = Pattern.compile("[<>,\\s\\[\\]?]+");

    private static final Pattern TYPE_NAME = Pattern.compile("[A-Za-z_$][\\w$]*(\\.[A-Za-z_$][\\w$]*)+");

    private static final int MIN_NAME = 4;

    private static final Set<Role> DATA = Set.of(Role.READ_MODEL, Role.VALUE_OBJECT, Role.ENTITY, Role.IDENTITY,
        Role.DOMAIN_EVENT, Role.DOMAIN_COMMAND, Role.AGGREGATE_ROOT);

    private MainSubject() {
    }

    /**
     * Settles the open types it can: by what they return as long as that settles any, then by their names, those
     * first that return no open type.
     *
     * @param model        the model
     * @param declarations the declared parts, with their aggregates and names
     * @param common       names of the common parts
     * @param open         the open types with the parts they are candidates of
     * @param byType       the assignments so far; settled types are added
     * @return {@code true} if a type was settled
     */
    static boolean decide(final ArchitectureModel model, final List<PartitionDeclaration> declarations,
            final Set<String> common, final Map<TypeRef, Set<String>> open,
            final SortedMap<TypeRef, PartitionAssignment> byType) {
        final Map<String, List<String>> names = names(declarations);
        boolean any = false;
        boolean progress = true;
        while (progress) {
            progress = false;
            for (final var entry : open.entrySet()) {
                if (!byType.containsKey(entry.getKey()) && byReturn(model, entry.getKey(),
                    candidates(common, entry.getValue()), byType)) {
                    progress = true;
                }
            }
            if (!progress) {
                for (final boolean waiting : new boolean[] {true, false}) {
                    for (final var entry : open.entrySet()) {
                        final TypeRef type = entry.getKey();
                        if (!byType.containsKey(type) && (!waiting || !returnsOpen(model, type, open, byType))
                            && byName(names, type, candidates(common, entry.getValue()), byType)) {
                            progress = true;
                        }
                    }
                    if (progress) {
                        break;
                    }
                }
            }
            any |= progress;
        }
        return any;
    }

    /** The names of each part: its aggregates and the words of its name, umlauts written out as in code. */
    private static Map<String, List<String>> names(final List<PartitionDeclaration> declarations) {
        final Map<String, List<String>> names = new LinkedHashMap<>();
        for (final PartitionDeclaration declaration : declarations) {
            final List<String> own = new ArrayList<>();
            declaration.aggregates().forEach(aggregate -> own.add(aggregate.simpleName()));
            for (final String word : declaration.name().split("[^\\p{L}\\p{N}]+")) {
                if (word.length() >= MIN_NAME) {
                    own.add(transliterated(word));
                }
            }
            names.put(declaration.name(), own);
        }
        return names;
    }

    /** The candidates without the common parts, if any other is left. */
    private static Set<String> candidates(final Set<String> common, final Set<String> parts) {
        final Set<String> result = new TreeSet<>(parts);
        if (result.stream().anyMatch(part -> !common.contains(part))) {
            result.removeAll(common);
        }
        return result;
    }

    private static boolean byReturn(final ArchitectureModel model, final TypeRef type, final Set<String> candidates,
            final SortedMap<TypeRef, PartitionAssignment> byType) {
        final TypeInfo info = model.types().get(type);
        // the accessors of data return their fields; what data returns is no evidence of its subject
        if (info == null || info.kind() == TypeKind.RECORD || DATA.stream().anyMatch(model.rolesOf(type)::has)) {
            return false;
        }
        final Set<String> parts = new TreeSet<>();
        TypeRef via = null;
        for (final TypeRef returned : returned(model, type)) {
            final PartitionAssignment assignment = byType.get(returned);
            if (assignment != null && candidates.contains(assignment.partition())) {
                parts.add(assignment.partition());
                via = via == null ? returned : via;
            }
        }
        if (parts.size() != 1) {
            return false;
        }
        byType.put(type, new PartitionAssignment(type, parts.iterator().next(), Basis.RETURN, via.simpleName()));
        return true;
    }

    private static boolean returnsOpen(final ArchitectureModel model, final TypeRef type,
            final Map<TypeRef, Set<String>> open, final SortedMap<TypeRef, PartitionAssignment> byType) {
        return returned(model, type).stream().anyMatch(returned -> open.containsKey(returned)
            && !byType.containsKey(returned));
    }

    private static boolean byName(final Map<String, List<String>> names, final TypeRef type,
            final Set<String> candidates, final SortedMap<TypeRef, PartitionAssignment> byType) {
        final String subject = subject(type.simpleName()).toLowerCase(Locale.ROOT);
        int best = 0;
        String winner = null;
        String matched = null;
        boolean tie = false;
        for (final String part : candidates) {
            for (final String name : names.getOrDefault(part, List.of())) {
                final int length = matchLength(subject, name);
                if (length > best) {
                    best = length;
                    winner = part;
                    matched = name;
                    tie = false;
                } else if (length == best && length > 0 && !part.equals(winner)) {
                    tie = true;
                }
            }
        }
        if (winner == null || tie) {
            return false;
        }
        byType.put(type, new PartitionAssignment(type, winner, Basis.NAME, matched));
        return true;
    }

    /** How much of the start of the subject a name covers, also without a plural ending; 0 if it does not. */
    private static int matchLength(final String subject, final String name) {
        final String lower = name.toLowerCase(Locale.ROOT);
        if (subject.startsWith(lower)) {
            return lower.length();
        }
        for (final String plural : PLURALS) {
            if (lower.endsWith(plural) && lower.length() - plural.length() >= MIN_NAME
                && subject.startsWith(lower.substring(0, lower.length() - plural.length()))) {
                return lower.length() - plural.length();
            }
        }
        return 0;
    }

    /** The name without a leading verb, e.g. {@code OrdersOfCustomer…} for {@code FindAll…}. */
    private static String subject(final String simpleName) {
        for (final String verb : VERBS) {
            if (simpleName.startsWith(verb) && simpleName.length() > verb.length()
                && Character.isUpperCase(simpleName.charAt(verb.length()))) {
                final String rest = simpleName.substring(verb.length());
                return rest.startsWith("All") && rest.length() > 3 && Character.isUpperCase(rest.charAt(3))
                    ? rest.substring(3) : rest;
            }
        }
        return simpleName;
    }

    /** The types of the model the methods of a type return, also as type arguments, e.g. {@code List<X>}. */
    private static Set<TypeRef> returned(final ArchitectureModel model, final TypeRef type) {
        final Set<TypeRef> result = new LinkedHashSet<>();
        final TypeInfo info = model.types().get(type);
        if (info == null) {
            return result;
        }
        for (final MethodInfo method : info.methods()) {
            add(model, result, type, method.returnType());
            for (final String name : TYPE_SEPARATORS.split(method.declaredReturnType())) {
                if (TYPE_NAME.matcher(name).matches()) {
                    add(model, result, type, TypeRef.of(name));
                }
            }
        }
        return result;
    }

    private static void add(final ArchitectureModel model, final Set<TypeRef> result, final TypeRef type,
            final TypeRef candidate) {
        if (candidate != null && !candidate.equals(type) && model.types().containsKey(candidate)) {
            result.add(candidate);
        }
    }

    private static String transliterated(final String word) {
        return word.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("Ä", "Ae").replace("Ö", "Oe")
            .replace("Ü", "Ue").replace("ß", "ss");
    }
}
