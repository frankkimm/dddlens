package de.kimmlingen.dddlens.application.service;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Labels of diagrams, legends and reports in the configured language ({@code en} or {@code de}).
 */
public final class Labels {

    private static final String BUNDLE = "de.kimmlingen.dddlens.application.labels";

    private final ResourceBundle bundle;

    private final Locale locale;

    private Labels(final Locale locale) {
        this.locale = locale;
        this.bundle = ResourceBundle.getBundle(BUNDLE, locale,
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    /**
     * Returns the labels of a language.
     *
     * @param language {@code en} or {@code de}; anything else falls back to English
     * @return the labels
     */
    public static Labels of(final String language) {
        return new Labels("de".equalsIgnoreCase(language) ? Locale.GERMAN : Locale.ROOT);
    }

    /**
     * Returns the language of the labels.
     *
     * @return {@code de} or {@code en}
     */
    public String language() {
        return Locale.GERMAN.equals(locale) ? "de" : "en";
    }

    /**
     * Returns a label, formatted with the arguments ({@link MessageFormat}).
     *
     * @param key       key
     * @param arguments arguments
     * @return the label; the key itself if unknown
     */
    public String get(final String key, final Object... arguments) {
        try {
            final String pattern = bundle.getString(key);
            return arguments.length == 0 ? pattern : new MessageFormat(pattern, locale).format(arguments);
        } catch (final MissingResourceException e) {
            return key;
        }
    }

    /**
     * Tells whether the bundle contains a key.
     *
     * @param key key
     * @return {@code true} if present
     */
    public boolean contains(final String key) {
        return bundle.containsKey(key);
    }

    /**
     * Returns all keys of the bundle.
     *
     * @return the keys
     */
    public java.util.Set<String> keys() {
        return bundle.keySet();
    }
}
