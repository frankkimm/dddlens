package de.kimmlingen.dddlens.domain.workspace;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Build of an application before its analysis: a command run in the project directory that refreshes the artifacts
 * in the local repository.
 *
 * @param directory absolute project directory
 * @param command   command as typed in a terminal
 * @param timeout   time limit; {@code null} if the default of the run applies
 */
public record Build(Path directory, String command, Duration timeout) {

    private static final Pattern TIMEOUT_PART = Pattern.compile("(\\d+)([smh])");

    /**
     * Parses a time limit such as {@code 90s}, {@code 20m}, {@code 1h} or {@code 1h30m}.
     *
     * @param text the time limit
     * @return the duration
     * @throws IllegalArgumentException for any other form
     */
    public static Duration parseTimeout(final String text) {
        final String compact = Objects.requireNonNull(text, "text").strip();
        final Matcher matcher = TIMEOUT_PART.matcher(compact);
        Duration duration = Duration.ZERO;
        int end = 0;
        while (matcher.find() && matcher.start() == end) {
            final long amount = Long.parseLong(matcher.group(1));
            duration = duration.plus(switch (matcher.group(2)) {
                case "s" -> Duration.ofSeconds(amount);
                case "m" -> Duration.ofMinutes(amount);
                default -> Duration.ofHours(amount);
            });
            end = matcher.end();
        }
        if (compact.isEmpty() || end != compact.length()) {
            throw new IllegalArgumentException("invalid duration '" + text + "'; use e.g. 90s, 20m, 1h or 1h30m");
        }
        return duration;
    }

    /**
     * Validates the components.
     *
     * @param directory absolute project directory
     * @param command   command; must not be blank
     * @param timeout   positive time limit or {@code null}
     */
    public Build {
        Objects.requireNonNull(directory, "directory");
        if (!directory.isAbsolute()) {
            throw new IllegalArgumentException("project directory must be absolute: " + directory);
        }
        directory = directory.normalize();
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("build command must not be blank");
        }
        command = command.strip();
        if (timeout != null && (timeout.isZero() || timeout.isNegative())) {
            throw new IllegalArgumentException("build timeout must be positive: " + timeout);
        }
    }

    /**
     * Time limit of this build.
     *
     * @param defaultTimeout time limit of the run
     * @return the own time limit or the default
     */
    public Duration timeoutOr(final Duration defaultTimeout) {
        return timeout != null ? timeout : defaultTimeout;
    }
}
