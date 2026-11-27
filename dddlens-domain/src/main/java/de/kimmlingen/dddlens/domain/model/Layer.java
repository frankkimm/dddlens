package de.kimmlingen.dddlens.domain.model;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Layer of the architecture a type belongs to, with the abbreviation shown in front of class names.
 *
 * @param name         name of the layer, e.g. {@code Inbound port}
 * @param abbreviation abbreviation, e.g. {@code in}
 */
public record Layer(String name, String abbreviation) {

    /** The domain. */
    public static final Layer DOMAIN = new Layer("Domain", "d");

    /** The application layer. */
    public static final Layer APPLICATION = new Layer("Application", "app");

    /** Inbound ports of the application. */
    public static final Layer INBOUND_PORT = new Layer("Inbound port", "in");

    /** Outbound ports of the application. */
    public static final Layer OUTBOUND_PORT = new Layer("Outbound port", "out");

    /** Inbound adapters. */
    public static final Layer INBOUND_ADAPTER = new Layer("Inbound adapter", "a.in");

    /** Outbound adapters. */
    public static final Layer OUTBOUND_ADAPTER = new Layer("Outbound adapter", "a.out");

    /** The layers known without configuration, in the order of the architecture. */
    public static final List<Layer> DEFAULTS = List.of(DOMAIN, APPLICATION, INBOUND_PORT, OUTBOUND_PORT,
        INBOUND_ADAPTER, OUTBOUND_ADAPTER);

    /** Order of the architecture: the known layers first, the others alphabetically by name. */
    public static final Comparator<Layer> ARCHITECTURE_ORDER = Comparator
        .comparingInt((Layer layer) -> DEFAULTS.contains(layer) ? DEFAULTS.indexOf(layer) : DEFAULTS.size())
        .thenComparing(Layer::name).thenComparing(Layer::abbreviation);

    /**
     * Validates the components.
     *
     * @param name         name; must not be blank
     * @param abbreviation abbreviation; must not be blank
     */
    public Layer {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(abbreviation, "abbreviation");
        if (name.isBlank() || abbreviation.isBlank()) {
            throw new IllegalArgumentException("name and abbreviation of a layer must not be blank");
        }
    }

    /**
     * Tells whether the layer is one of the layers known without configuration.
     *
     * @return {@code true} for a layer of {@link #DEFAULTS}
     */
    public boolean isDefault() {
        return DEFAULTS.contains(this);
    }
}
