package de.kimmlingen.dddlens.acceptance.fixture.nostyle;

/**
 * Part of a small program without a recognisable architecture style.
 */
public class Calculator {

    private final Settings settings;

    /**
     * Creates the calculator.
     *
     * @param settings the settings
     */
    public Calculator(final Settings settings) {
        this.settings = settings;
    }

    /**
     * Adds with the precision of the settings.
     *
     * @param a first number
     * @param b second number
     * @return the sum
     */
    public double add(final double a, final double b) {
        return Math.round((a + b) * settings.scale()) / (double) settings.scale();
    }
}
