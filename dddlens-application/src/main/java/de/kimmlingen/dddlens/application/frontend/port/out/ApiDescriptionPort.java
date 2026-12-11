package de.kimmlingen.dddlens.application.frontend.port.out;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.Optional;

/**
 * Reads a description of interfaces, e.g. a specification of HTTP interfaces or of message channels, from its text.
 * The text is given; reading files, artifacts or addresses is left to the caller, also for the further documents a
 * description refers to.
 */
public interface ApiDescriptionPort {

    /**
     * Reads a description.
     *
     * @param name   name to give the specification if the text names none
     * @param source where the text comes from, for the report
     * @param text   the text of the description
     * @return the specification with its operations; empty if the text is no description of this format
     */
    Optional<ApiSpecification> read(String name, String source, String text);

    /**
     * Reads a description that may refer to further documents, e.g. with {@code $ref} to files next to it. By
     * default the references are not followed.
     *
     * @param name       name to give the specification if the text names none
     * @param source     where the text comes from, for the report
     * @param text       the text of the description
     * @param references reads the documents the description refers to
     * @return the specification; empty if the text is no description of this format
     */
    default Optional<ApiSpecification> read(final String name, final String source, final String text,
            final References references) {
        return read(name, source, text);
    }

    /**
     * Reads the documents a description refers to. Locations are absolute: a file ({@code file:}), an entry of a
     * jar ({@code jar:file:…!/entry}) or an address ({@code http:}, {@code https:}).
     */
    interface References {

        /** Reads nothing: references stay unresolved. */
        References NONE = new References() {

            @Override
            public String location() {
                return null;
            }

            @Override
            public Optional<String> read(final String location) {
                return Optional.empty();
            }
        };

        /**
         * Tells the location of the description itself, which relative references are resolved against.
         *
         * @return the absolute location; {@code null} if unknown, then only references within the description work
         */
        String location();

        /**
         * Reads the text of a document.
         *
         * @param location the absolute location
         * @return the text; empty if it cannot be read
         */
        Optional<String> read(String location);
    }
}
