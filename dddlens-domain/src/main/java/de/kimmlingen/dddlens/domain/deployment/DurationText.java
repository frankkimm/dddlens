package de.kimmlingen.dddlens.domain.deployment;

import java.time.Duration;
import java.util.Objects;

/**
 * Durations as written in manifests, e.g. {@code 30s}, {@code 1m30s} or {@code 250ms}.
 */
public final class DurationText {

    private DurationText() {
    }

    /**
     * Reads a duration.
     *
     * @param text e.g. {@code 1m30s}; a bare number counts as seconds
     * @return the duration; {@code null} if the text is no duration
     */
    public static Duration parse(final String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        final String value = text.trim();
        if (value.chars().allMatch(Character::isDigit)) {
            return Duration.ofSeconds(Long.parseLong(value));
        }
        final java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)(ms|h|m|s)")
            .matcher(value);
        Duration result = Duration.ZERO;
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() != end) {
                return null;
            }
            end = matcher.end();
            final double amount = Double.parseDouble(matcher.group(1));
            result = result.plusMillis(Math.round(amount * switch (matcher.group(2)) {
                case "h" -> 3_600_000;
                case "m" -> 60_000;
                case "s" -> 1_000;
                default -> 1;
            }));
        }
        return end == value.length() && end > 0 ? result : null;
    }

    /**
     * Writes a duration short, e.g. {@code 30s} or {@code 250ms}.
     *
     * @param duration the duration
     * @return the text
     */
    public static String of(final Duration duration) {
        Objects.requireNonNull(duration, "duration");
        final long millis = duration.toMillis();
        if (millis % 60_000 == 0 && millis > 0) {
            return millis / 60_000 + "m";
        }
        return millis % 1_000 == 0 ? millis / 1_000 + "s" : millis + "ms";
    }
}
