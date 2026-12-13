package de.kimmlingen.dddlens.domain.deployment;

import java.util.List;
import java.util.Objects;

/**
 * An environment deliveries go to, named after its namespace or after the name of the definition.
 *
 * @param id        the name of the environment, e.g. {@code test}
 * @param parts     the named parts of the name in their order, used to sort; {@code [id]} if none
 * @param namespace the namespace; empty if the environment spans several
 * @param cluster   the cluster; empty if not known
 */
public record Environment(String id, List<String> parts, String namespace, String cluster)
        implements Comparable<Environment> {

    /**
     * Validates and copies.
     *
     * @param id        not blank
     * @param parts     {@code null} or empty becomes {@code [id]}
     * @param namespace {@code null} becomes empty
     * @param cluster   {@code null} becomes empty
     */
    public Environment {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("an environment needs a name");
        }
        parts = parts == null || parts.isEmpty() ? List.of(id) : List.copyOf(parts);
        namespace = namespace == null ? "" : namespace;
        cluster = cluster == null ? "" : cluster;
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final Environment other) {
        Objects.requireNonNull(other, "other");
        for (int index = 0; index < Math.min(parts.size(), other.parts.size()); index++) {
            final int byPart = comparePart(parts.get(index), other.parts.get(index));
            if (byPart != 0) {
                return byPart;
            }
        }
        final int bySize = Integer.compare(parts.size(), other.parts.size());
        return bySize != 0 ? bySize : id.compareTo(other.id);
    }

    private static int comparePart(final String left, final String right) {
        final boolean numbers = !left.isEmpty() && !right.isEmpty() && left.length() < 10 && right.length() < 10
            && left.chars().allMatch(Character::isDigit) && right.chars().allMatch(Character::isDigit);
        return numbers ? Integer.compare(Integer.parseInt(left), Integer.parseInt(right)) : left.compareTo(right);
    }
}
