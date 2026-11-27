package de.kimmlingen.dddlens.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a type belongs: its layer and its module, each optional.
 *
 * @param layer  layer, {@code null} if unknown
 * @param module module, {@code null} if unknown
 * @param part   declared part of the application, {@code null} if none
 */
public record TypePlacement(Layer layer, ModuleRef module, PartRef part) {

    /**
     * Creates a placement without part.
     *
     * @param layer  layer or {@code null}
     * @param module module or {@code null}
     */
    public TypePlacement(final Layer layer, final ModuleRef module) {
        this(layer, module, null);
    }

    /**
     * Returns the abbreviation shown in front of the class name.
     *
     * @param showLayer  {@code true} to include the layer
     * @param showModule {@code true} to include the module
     * @return e.g. {@code in:aiw}, {@code in} or {@code aiw}; empty if no shown part is known
     */
    public String abbreviation(final boolean showLayer, final boolean showModule) {
        return abbreviation(showLayer, showModule, false);
    }

    /**
     * Returns the abbreviation shown in front of the class name, with the part if wanted.
     *
     * @param showLayer  {@code true} to include the layer
     * @param showModule {@code true} to include the module
     * @param showPart   {@code true} to include the part
     * @return e.g. {@code in:aiw:ord}; empty if no shown part is known
     */
    public String abbreviation(final boolean showLayer, final boolean showModule, final boolean showPart) {
        final List<String> parts = new ArrayList<>();
        if (showLayer && layer != null) {
            parts.add(layer.abbreviation());
        }
        if (showModule && module != null) {
            parts.add(module.abbreviation());
        }
        if (showPart && part != null) {
            parts.add(part.abbreviation());
        }
        return String.join(":", parts);
    }

    /**
     * Tells whether nothing is known.
     *
     * @return {@code true} without layer and module
     */
    /**
     * Returns this placement with a part.
     *
     * @param newPart the part
     * @return the placement
     */
    public TypePlacement withPart(final PartRef newPart) {
        return new TypePlacement(layer, module, newPart);
    }

    public boolean isEmpty() {
        return layer == null && module == null && part == null;
    }
}
