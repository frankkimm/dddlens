package de.kimmlingen.dddlens.domain.api;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Address of a channel in a contract, possibly with parameters in braces, e.g. {@code orders.{region}.placed}.
 *
 * @param text       the address as the contract writes it
 * @param parameters names of its parameters in order of appearance
 */
public record AddressTemplate(String text, List<String> parameters) {

    private static final Pattern PARAMETER = Pattern.compile("\\{([^{}]+)}");

    /** What a parameter stands for: one part of an address, without separators. */
    private static final String PARAMETER_VALUE = "[^.:/]+";

    /**
     * Validates the text and reads the parameters from it.
     *
     * @param text       the address, not blank; it is stripped
     * @param parameters ignored; the parameters follow from the text
     */
    public AddressTemplate {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("an address needs a text");
        }
        text = text.strip();
        final List<String> names = new ArrayList<>();
        final Matcher matcher = PARAMETER.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1).strip());
        }
        parameters = List.copyOf(names);
    }

    /**
     * Creates an address from its text.
     *
     * @param text the address, not blank
     * @return the address
     */
    public static AddressTemplate of(final String text) {
        return new AddressTemplate(text, null);
    }

    /**
     * Tells whether the address has parameters.
     *
     * @return {@code true} for a template, {@code false} for a fixed address
     */
    public boolean templated() {
        return !parameters.isEmpty();
    }

    /**
     * Tells whether an address used in code or configuration is this address: equal to a fixed address, or matching
     * a template where each parameter stands for one part without separators ({@code .}, {@code :}, {@code /}).
     *
     * @param value the address, may be {@code null}
     * @return {@code true} if it is this address
     */
    public boolean matches(final String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        if (!templated()) {
            return text.equals(value.strip());
        }
        final StringBuilder regex = new StringBuilder();
        final Matcher matcher = PARAMETER.matcher(text);
        int last = 0;
        while (matcher.find()) {
            regex.append(Pattern.quote(text.substring(last, matcher.start()))).append(PARAMETER_VALUE);
            last = matcher.end();
        }
        regex.append(Pattern.quote(text.substring(last)));
        return value.strip().matches(regex.toString());
    }
}
