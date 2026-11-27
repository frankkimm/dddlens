package de.kimmlingen.dddlens.adapter.out.profiles;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Recognises the layers of an application from the segments of its packages, relative to the base package. Each
 * layer has a list of synonyms; the first segment decides the area, further segments the direction and kind.
 */
public final class PackageSegments {

    /** First segments of the domain. */
    public static final Set<String> DOMAIN = Set.of("domain", "model", "core");

    /** First segments of the application. */
    public static final Set<String> APPLICATION = Set.of("application", "usecase", "app");

    /** First segments of the adapters. */
    public static final Set<String> ADAPTER = Set.of("adapter", "adapters", "infrastructure");

    /** Segments of the inbound direction. */
    public static final Set<String> INBOUND = Set.of("in", "inbound", "primary");

    /** Segments of the outbound direction. */
    public static final Set<String> OUTBOUND = Set.of("out", "outbound", "secondary");

    /** Segments of the data types of the application. */
    public static final Set<String> MODEL = Set.of("model", "models");

    /** Segments of services. */
    public static final Set<String> SERVICE = Set.of("service", "services");

    /**
     * Segments of technical types that need no role: transfer objects of the interfaces, errors, utilities and
     * mappers.
     */
    public static final Set<String> TECHNICAL = Set.of("dto", "dtos", "error", "errors", "exception", "exceptions",
        "util", "utils", "helper", "helpers", "mapper", "mappers");

    /** Segments of generated interfaces and of clients of other systems; a package below them belongs to no area. */
    public static final Set<String> GENERATED = Set.of("api", "generated", "client", "clients");

    /** Area of a package. */
    public enum Area {

        /** The domain model. */
        DOMAIN,

        /** Use cases, ports, services and data types of the application. */
        APPLICATION,

        /** Inbound and outbound adapters. */
        ADAPTER,

        /** Anything else, e.g. the base package itself or a generated API. */
        OTHER
    }

    private PackageSegments() {
    }

    /**
     * The area of a package: the first segment that names a layer decides, at any depth, so that applications cut
     * by business context first ({@code lending.patron.model}) are recognised like those cut by layer first
     * ({@code domain.order}).
     *
     * @param relativePackage package relative to the base package
     * @return the area
     */
    public static Area area(final String relativePackage) {
        final List<String> segments = segments(relativePackage);
        final int index = areaIndex(segments);
        if (index < 0) {
            return Area.OTHER;
        }
        final String segment = segments.get(index);
        if (DOMAIN.contains(segment)) {
            return Area.DOMAIN;
        }
        return APPLICATION.contains(segment) ? Area.APPLICATION : Area.ADAPTER;
    }

    /**
     * Tells whether a package below the segment of its area has a segment of a list, e.g. {@code in} in
     * {@code application.port.in} or in {@code ordering.application.port.in}.
     *
     * @param relativePackage package relative to the base package
     * @param synonyms        the segments looked for
     * @return {@code true} if one of the further segments is in the list
     */
    public static boolean has(final String relativePackage, final Set<String> synonyms) {
        final List<String> segments = segments(relativePackage);
        final int index = areaIndex(segments);
        return segments.stream().skip(index < 0 ? 1 : index + 1).anyMatch(synonyms::contains);
    }

    /**
     * Pattern of the area a package lies in, e.g. {@code domain..} or {@code lending.patron.model..}.
     *
     * @param relativePackage package relative to the base package
     * @return the segments up to the one of the area with an open end, the first segment without area, empty for
     *     the base package
     */
    public static String root(final String relativePackage) {
        final List<String> segments = segments(relativePackage);
        if (segments.isEmpty()) {
            return "";
        }
        final int index = areaIndex(segments);
        return String.join(".", segments.subList(0, Math.max(index, 0) + 1)) + "..";
    }

    /**
     * Position of the first segment that names a layer; packages of generated interfaces such as
     * {@code api.command.rest.model} have no area, even if a later segment names one.
     */
    private static int areaIndex(final List<String> segments) {
        for (int i = 0; i < segments.size(); i++) {
            final String segment = segments.get(i);
            if (GENERATED.contains(segment)) {
                return -1;
            }
            if (DOMAIN.contains(segment) || APPLICATION.contains(segment) || ADAPTER.contains(segment)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Deepest common package of several packages with an open end; if the common package lies below a segment of
     * the given direction, the pattern ends at that segment, e.g. {@code adapter.in..} for
     * {@code adapter.in.rest} and {@code adapter.in.web}, and also for {@code adapter.in.rest} alone.
     *
     * @param relativePackages packages relative to the base package, not empty
     * @param direction        segments of the direction, empty for none
     * @return the pattern, {@code null} without packages or without a common segment
     */
    public static String commonPattern(final Collection<String> relativePackages, final Set<String> direction) {
        if (relativePackages.isEmpty()) {
            return null;
        }
        List<String> common = null;
        for (final String relativePackage : relativePackages) {
            final List<String> segments = segments(relativePackage);
            if (common == null) {
                common = new ArrayList<>(segments);
            } else {
                int length = 0;
                while (length < common.size() && length < segments.size()
                    && common.get(length).equals(segments.get(length))) {
                    length++;
                }
                common = new ArrayList<>(common.subList(0, length));
            }
        }
        if (common == null || common.isEmpty()) {
            return null;
        }
        for (int i = 1; i < common.size(); i++) {
            if (direction.contains(common.get(i))) {
                return String.join(".", common.subList(0, i + 1)) + "..";
            }
        }
        return String.join(".", common) + "..";
    }

    /**
     * The segments of a package.
     *
     * @param relativePackage package relative to the base package
     * @return the segments, empty for the base package
     */
    public static List<String> segments(final String relativePackage) {
        return relativePackage.isEmpty() ? List.of() : Arrays.asList(relativePackage.split("\\."));
    }
}
