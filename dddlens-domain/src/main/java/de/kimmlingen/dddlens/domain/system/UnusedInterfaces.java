package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.documentation.UnusedInterface;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Finds the interfaces of the analysed applications that no relation of the system reaches: offered interfaces and
 * endpoints without an interface relation to them, and named channels the application receives without a channel
 * relation. If a declared relation reaches an application without naming one of its interfaces, its interfaces
 * without a relation have an undetermined consumer instead.
 */
public final class UnusedInterfaces {

    /**
     * Finds the interfaces.
     *
     * @param system the system model
     * @return the interfaces without a known consumer, sorted by application and name
     */
    public List<UnusedInterface> find(final SystemModel system) {
        Objects.requireNonNull(system, "system");
        final List<UnusedInterface> result = new ArrayList<>();
        for (final SystemParticipant participant : system.participants()) {
            if (!(participant instanceof SystemParticipant.ApplicationParticipant application)
                || application.failure() != null) {
                continue;
            }
            final String name = application.name();
            final boolean undetermined = system.interfaceRelations().stream()
                .anyMatch(relation -> relation.to().participant().equals(name) && relation.to().type() == null);
            final UnusedInterface.Certainty certainty = undetermined ? UnusedInterface.Certainty.CONSUMER_UNDETERMINED
                : UnusedInterface.Certainty.UNUSED;
            for (final OfferedInterface offered : application.offered()) {
                final boolean reached = system.interfaceRelations().stream()
                    .anyMatch(relation -> relation.to().participant().equals(name)
                        && offered.type().equals(relation.to().type()));
                if (!reached) {
                    result.add(new UnusedInterface(name, offered.type().qualifiedName(), certainty));
                }
            }
            for (final MessageChannel channel : application.channels()) {
                if (channel.flow() != MessageChannel.Flow.IN || !channel.named()) {
                    continue;
                }
                final boolean reached = system.channelRelations().stream()
                    .anyMatch(relation -> relation.to().equals(name) && relation.channel().equals(channel.name()));
                if (!reached) {
                    result.add(new UnusedInterface(name, channel.name(), UnusedInterface.Certainty.UNUSED));
                }
            }
        }
        return result.stream().distinct().sorted().toList();
    }

    /**
     * Returns the interfaces of one application without a known consumer.
     *
     * @param system      the system model
     * @param application name of the application
     * @return its interfaces, sorted by name
     */
    public List<UnusedInterface> of(final SystemModel system, final String application) {
        return find(system).stream().filter(unused -> unused.application().equals(application)).toList();
    }
}
