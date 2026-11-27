package de.kimmlingen.dddlens.adapter.out.render.picture;

/**
 * Arrangement of a class diagram.
 *
 * @param aggregatesLeft {@code true} to place the frames on the left and everything else right of them; the edges
 *                       outside the frames are then written backwards
 * @param hint           comment above the invisible edges that PlantUML uses for this arrangement
 */
public record Layout(boolean aggregatesLeft, String hint) {

    /** Top down, the default arrangement. */
    public static final Layout DOWN = new Layout(false, "");

    /**
     * Applies the defaults.
     *
     * @param aggregatesLeft frames on the left
     * @param hint           comment; {@code null} becomes empty
     */
    public Layout {
        hint = hint == null ? "" : hint;
    }

    /**
     * Returns the arrangement with the frames on the left.
     *
     * @param hint comment above the invisible PlantUML edges
     * @return the arrangement
     */
    public static Layout aggregatesLeft(final String hint) {
        return new Layout(true, hint);
    }
}
