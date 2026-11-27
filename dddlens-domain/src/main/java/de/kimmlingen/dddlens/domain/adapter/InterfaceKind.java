package de.kimmlingen.dddlens.domain.adapter;

import java.util.Locale;

/**
 * Kind of an interface at the edge of an application.
 */
public enum InterfaceKind {

    /** Java interface implemented by an inbound adapter; the kind of every interface before others were known. */
    JAVA_API,

    /** HTTP interface for programs. */
    REST,

    /** HTTP interface of a web user interface that delivers HTML pages. */
    WEB,

    /** Message channel. */
    CHANNEL,

    /** Access to a database. */
    DATABASE;

    /**
     * Name for exports, e.g. {@code java-api}.
     *
     * @return the name in kebab case
     */
    public String label() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Finds a kind by its label.
     *
     * @param label the label, case-insensitive; {@code null} or unknown gives {@link #JAVA_API}
     * @return the kind
     */
    public static InterfaceKind ofLabel(final String label) {
        if (label == null) {
            return JAVA_API;
        }
        for (final InterfaceKind kind : values()) {
            if (kind.label().equalsIgnoreCase(label.strip())) {
                return kind;
            }
        }
        return JAVA_API;
    }
}
