package de.kimmlingen.dddlens.acceptance.fixture.nostyle;

/**
 * Output of a small program without a recognisable architecture style.
 */
public class Printer {

    /**
     * Formats a number.
     *
     * @param value the number
     * @return the text
     */
    public String print(final double value) {
        return String.valueOf(value);
    }
}
