package de.kimmlingen.dddlens.domain.system;

import java.util.Comparator;
import java.util.Objects;

/**
 * A box of the system that can belong to a system: an application, a frontend or an external system. Frontends can be
 * named like applications, so the kind is part of the reference.
 *
 * @param kind kind of the box
 * @param name its name
 */
public record MemberRef(Kind kind, String name) implements Comparable<MemberRef> {

    private static final Comparator<MemberRef> ORDER = Comparator.comparing(MemberRef::kind)
        .thenComparing(MemberRef::name);

    /**
     * Validates.
     *
     * @param kind not {@code null}
     * @param name not {@code null}
     */
    public MemberRef {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(name, "name");
    }

    /**
     * An application.
     *
     * @param name its name
     * @return the reference
     */
    public static MemberRef application(final String name) {
        return new MemberRef(Kind.APPLICATION, name);
    }

    /**
     * A frontend.
     *
     * @param name its name
     * @return the reference
     */
    public static MemberRef frontend(final String name) {
        return new MemberRef(Kind.FRONTEND, name);
    }

    /**
     * An external system.
     *
     * @param name its name
     * @return the reference
     */
    public static MemberRef external(final String name) {
        return new MemberRef(Kind.EXTERNAL, name);
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final MemberRef other) {
        return ORDER.compare(this, other);
    }

    /** Kind of a box. */
    public enum Kind {
        /** An application of the workspace. */
        APPLICATION,
        /** A frontend of the workspace. */
        FRONTEND,
        /** An external system. */
        EXTERNAL
    }
}
