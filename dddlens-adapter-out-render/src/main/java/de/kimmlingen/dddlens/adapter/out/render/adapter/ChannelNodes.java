package de.kimmlingen.dddlens.adapter.out.render.adapter;

import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.EdgeKind;
import de.kimmlingen.dddlens.adapter.out.render.adapter.AdapterGraph.Node;
import de.kimmlingen.dddlens.domain.adapter.MessageChannel;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The channels of messages in the diagrams of the adapters: one node per named channel a sending adapter sends to or
 * a listener receives from, with the types of its messages and the contract channel it is assigned to.
 */
final class ChannelNodes {

    private final Map<String, String> contractChannels;
    private final Function<String, String> contractLine;
    private final String sends;
    private final String receives;

    /**
     * Creates the builder.
     *
     * @param contractChannels title or name of the contract channel per name of a channel; empty if unknown
     * @param contractLine     the line naming the contract channel, given its title
     * @param sends            label of the edge from a sender to its channel
     * @param receives         label of the edge from a channel to its receiver
     */
    ChannelNodes(final Map<String, String> contractChannels, final Function<String, String> contractLine,
            final String sends, final String receives) {
        this.contractChannels = contractChannels;
        this.contractLine = contractLine;
        this.sends = sends;
        this.receives = receives;
    }

    /**
     * Adds the channels an adapter sends to, each with an edge from the adapter.
     *
     * @param graph    the diagram
     * @param adapter  identifier of the adapter's node
     * @param channels the channels
     */
    void addSent(final AdapterGraph graph, final String adapter, final List<MessageChannel> channels) {
        channels.stream().filter(MessageChannel::named).forEach(channel -> {
            graph.add(node(channel));
            graph.connect(adapter, id(channel), EdgeKind.ASSOCIATION, sends);
        });
    }

    /**
     * Adds the channels an adapter receives from, each with an edge to the adapter.
     *
     * @param graph    the diagram
     * @param adapter  identifier of the adapter's node
     * @param channels the channels
     */
    void addReceived(final AdapterGraph graph, final String adapter, final List<MessageChannel> channels) {
        channels.stream().filter(MessageChannel::named).forEach(channel -> {
            graph.add(node(channel));
            graph.connect(id(channel), adapter, EdgeKind.ASSOCIATION, receives);
        });
    }

    private Node node(final MessageChannel channel) {
        final List<String> lines = new ArrayList<>();
        channel.messageTypes().stream().map(TypeRef::simpleName).forEach(lines::add);
        final String contract = contractChannels.get(channel.name());
        if (contract != null) {
            lines.add(contractLine.apply(contract));
        }
        return new Node(id(channel), channel.name(), "MC", "Channel", lines, List.of());
    }

    private static String id(final MessageChannel channel) {
        return "channel:" + channel.technology().label() + ":" + channel.name();
    }
}
