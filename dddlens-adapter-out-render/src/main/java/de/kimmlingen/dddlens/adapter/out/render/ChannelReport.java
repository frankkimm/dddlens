package de.kimmlingen.dddlens.adapter.out.render;

import de.kimmlingen.dddlens.application.service.Labels;
import de.kimmlingen.dddlens.domain.adapter.ConfigurationValue;
import de.kimmlingen.dddlens.domain.adapter.Destination;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Section of the assignment report about the message channels: per channel the key of the configuration it is named
 * by, its values per profile and where the name comes from; channels whose target is known only at run time are
 * listed as open with the class and method that send or receive.
 */
final class ChannelReport {

    /** A value read from an environment variable, with or without default. */
    private static final Pattern ENVIRONMENT = Pattern.compile("^\\$\\{[A-Z][A-Z0-9_]*(?::[^}]*)?}$");

    private ChannelReport() {
    }

    /**
     * Appends the section; nothing without channels.
     *
     * @param channels the channels of the application
     * @param labels   labels in the configured language
     * @param out      lines of the report
     */
    static void render(final List<MessageChannel> channels, final Labels labels, final List<String> out) {
        if (channels.isEmpty()) {
            return;
        }
        out.add("## " + labels.get("report.channels"));
        out.add("");
        out.add(labels.get("report.channels.intro"));
        out.add("");
        final List<MessageChannel> open = new ArrayList<>();
        final List<String> rows = new ArrayList<>();
        for (final MessageChannel channel : channels) {
            if (!channel.named()) {
                open.add(channel);
                continue;
            }
            final ConfigurationValue configuration = channel.configuration();
            rows.add("| `" + escape(channel.name()) + "` | " + channel.technology().label() + " | "
                + labels.get("report.channels.flow." + channel.flow().label()) + " | " + place(channel) + " | "
                + (configuration == null ? "–" : "`" + escape(configuration.key()) + "`") + " | "
                + (configuration == null ? "–" : values(configuration.values(), labels)) + " | "
                + target(channel.destination()) + " | " + distribution(channel.destination(), labels) + " | "
                + labels.get("report.channels.basis." + channel.source().label()) + " |");
        }
        if (!rows.isEmpty()) {
            out.add("| " + labels.get("report.channels.channel") + " | " + labels.get("report.channels.technology")
                + " | " + labels.get("report.channels.flow") + " | " + labels.get("report.channels.place") + " | "
                + labels.get("report.channels.key") + " | " + labels.get("report.channels.values") + " | "
                + labels.get("report.channels.target") + " | " + labels.get("report.channels.distribution") + " | "
                + labels.get("report.channels.basis") + " |");
            out.add("|---|---|---|---|---|---|---|---|---|");
            out.addAll(rows);
            out.add("");
        }
        if (!open.isEmpty()) {
            out.add("### " + labels.get("report.channels.open"));
            out.add("");
            out.add(labels.get("report.channels.open.intro"));
            out.add("");
            open.forEach(channel -> out.add("- " + place(channel) + " (" + channel.technology().label() + ", "
                + labels.get("report.channels.flow." + channel.flow().label()) + ")"));
            out.add("");
        }
    }

    /** The class and method that send or receive. */
    private static String place(final MessageChannel channel) {
        return "`" + channel.type().qualifiedName() + (channel.method() == null ? "" : "#" + channel.method()) + "`";
    }

    /** The address at the broker and the queue or subscription a receiver reads through. */
    private static String target(final Destination destination) {
        if (destination == null || destination.address() == null && destination.subscription() == null) {
            return "–";
        }
        return "`" + escape((destination.address() == null ? "" : destination.address())
            + (destination.subscription() == null ? "" : " / " + destination.subscription())).strip() + "`";
    }

    /** How the broker hands on the messages, per profile. */
    private static String distribution(final Destination destination, final Labels labels) {
        if (destination == null || destination.distribution().isEmpty()) {
            return "–";
        }
        final List<String> result = new ArrayList<>();
        destination.distribution().forEach((profile, kind) -> result.add((profile.equals(
            ConfigurationValue.DEFAULT_PROFILE) ? labels.get("report.channels.defaultProfile") : profile) + ": "
            + labels.get("report.channels.distribution." + kind.name())));
        return String.join("; ", result);
    }

    /** The values per profile, those read from an environment variable marked as such. */
    private static String values(final Map<String, String> values, final Labels labels) {
        if (values.isEmpty()) {
            return labels.get("report.channels.noValue");
        }
        final List<String> result = new ArrayList<>();
        values.forEach((profile, value) -> result.add((profile.equals(ConfigurationValue.DEFAULT_PROFILE)
            ? labels.get("report.channels.defaultProfile") : profile) + ": `" + escape(value) + "`"
            + (ENVIRONMENT.matcher(value).matches() ? " (" + labels.get("report.channels.environment") + ")" : "")));
        return String.join("; ", result);
    }

    private static String escape(final String text) {
        return text.replace("|", "\\|");
    }
}
