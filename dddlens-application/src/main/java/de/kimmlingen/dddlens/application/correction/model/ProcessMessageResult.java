package de.kimmlingen.dddlens.application.correction.model;

import java.util.List;

/**
 * The assignments of messages to channels the configuration of an application holds after a change.
 *
 * @param application name of the application
 * @param file        the configuration file written
 * @param messages    the assignments, as {@code message → channel}
 */
public record ProcessMessageResult(String application, String file, List<String> messages) {

    /**
     * Copies the list.
     *
     * @param application name of the application
     * @param file        the file
     * @param messages    {@code null} becomes empty
     */
    public ProcessMessageResult {
        messages = messages == null ? List.of() : List.copyOf(messages);
    }
}
