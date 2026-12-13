package de.kimmlingen.dddlens.application.diagrams.port.out;

import java.util.Optional;

/**
 * Keeps rendered images between runs, by a key computed from everything the image depends on.
 */
public interface ImageCachePort {

    /** A cache that keeps nothing. */
    ImageCachePort NONE = new ImageCachePort() {
        @Override
        public Optional<String> read(final String key) {
            return Optional.empty();
        }

        @Override
        public void write(final String key, final String svg) {
            // keeps nothing
        }
    };

    /**
     * Reads an image.
     *
     * @param key the key, a SHA-256 in hex
     * @return the image; empty if it is not kept or cannot be read
     */
    Optional<String> read(String key);

    /**
     * Keeps an image; a failure to write is no error, the image is then rendered again next time.
     *
     * @param key the key, a SHA-256 in hex
     * @param svg the image
     */
    void write(String key, String svg);
}
