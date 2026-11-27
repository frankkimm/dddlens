package de.kimmlingen.dddlens.domain.history;

import java.time.Instant;
import java.util.Objects;

/**
 * A recorded state of the workspace: a commit of its repository.
 *
 * @param id      full commit id
 * @param time    when it was committed
 * @param author  name of the author
 * @param subject first line of the message
 */
public record Revision(String id, Instant time, String author, String subject) {

    /**
     * Validates the components.
     *
     * @param id      not blank
     * @param time    not {@code null}
     * @param author  {@code null} becomes empty
     * @param subject {@code null} becomes empty
     */
    public Revision {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        Objects.requireNonNull(time, "time");
        author = author == null ? "" : author;
        subject = subject == null ? "" : subject;
    }

    /**
     * Returns the short form of the commit id.
     *
     * @return the first seven characters
     */
    public String shortId() {
        return id.length() <= 7 ? id : id.substring(0, 7);
    }
}
