package de.kimmlingen.dddlens.domain.system;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The systems the boxes of the overview belong to: each system once, in the order of the colors, and per box its
 * system.
 *
 * @param systems     the systems, sorted by name, each with its color
 * @param memberships per application, frontend and external system with a system that system
 */
public record SystemGroups(List<SystemMembership> systems, Map<MemberRef, SystemMembership> memberships) {

    /** No box belongs to a system. */
    public static final SystemGroups NONE = new SystemGroups(null, null);

    /**
     * Copies.
     *
     * @param systems     {@code null} becomes empty
     * @param memberships {@code null} becomes empty
     */
    public SystemGroups {
        systems = systems == null ? List.of() : List.copyOf(systems);
        memberships = memberships == null ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(memberships));
    }

    /**
     * Whether any box belongs to a system.
     *
     * @return {@code true} without systems
     */
    public boolean isEmpty() {
        return systems.isEmpty();
    }

    /**
     * The system of a box.
     *
     * @param member the box
     * @return its system, if it has one
     */
    public Optional<SystemMembership> of(final MemberRef member) {
        return Optional.ofNullable(memberships.get(member));
    }

    /**
     * The system of a box of the overview by its name. A frontend may stand as external system or, when analysed, as
     * application. An external box is the external system, else the frontend; any other box the frontend first,
     * whose entry in the workspace is meant for it even if a component of the catalogue bears the same name, else
     * the application.
     *
     * @param name     name of the box
     * @param external whether the overview shows the box as external system
     * @return its system, if it has one
     */
    public Optional<SystemMembership> ofBox(final String name, final boolean external) {
        return external ? of(MemberRef.external(name)).or(() -> of(MemberRef.frontend(name)))
            : of(MemberRef.frontend(name)).or(() -> of(MemberRef.application(name)));
    }

    /**
     * Whether a box without system stands next to boxes with one, so that the legend names boxes without system.
     *
     * @param members all boxes drawn
     * @return {@code true} if systems exist and one of the boxes has none
     */
    public boolean someWithout(final List<MemberRef> members) {
        return !isEmpty() && members.stream().anyMatch(member -> !memberships.containsKey(member));
    }
}
