package de.kimmlingen.dddlens.adapter.out.output.export.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AggregateAccess;
import de.kimmlingen.dddlens.domain.usecase.Continuation;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
import de.kimmlingen.dddlens.domain.usecase.HandoverDerivation;
import de.kimmlingen.dddlens.domain.usecase.OpenEnd;
import de.kimmlingen.dddlens.domain.usecase.Participant;
import de.kimmlingen.dddlens.domain.usecase.UseCaseView;
import java.util.List;

/**
 * Views of the use cases in the model export: per use case its entry, input, kind, participants per layer with their
 * part, touched aggregates, endpoints, open ends and continuations in other applications.
 */
final class UseCasesExport {

    private UseCasesExport() {
    }

    /**
     * Converts the views; {@code null} without views, so that the section is left out.
     *
     * @param views the views of the run
     * @return the exported views or {@code null}
     */
    static List<UseCaseExport> of(final List<UseCaseView> views) {
        return views.isEmpty() ? null : views.stream().map(UseCasesExport::view).toList();
    }

    private static UseCaseExport view(final UseCaseView view) {
        return new UseCaseExport(view.entry().type().qualifiedName(), view.entry().kind().name(),
            view.entry().channel(), view.entry().operations().isEmpty() ? null : view.entry().operations(),
            name(view.input()), view.kind().name(),
            view.participants().stream().map(UseCasesExport::participant).toList(),
            view.aggregates().stream().map(UseCasesExport::aggregate).toList(),
            view.endpoints().stream().map(UseCasesExport::endpoint).toList(),
            view.openEnds().stream().map(UseCasesExport::openEnd).toList(),
            view.continuations().isEmpty() ? null : view.continuations().stream()
                .map(UseCasesExport::continuation).toList(),
            view.edges().isEmpty() ? null : view.edges().stream()
                .map(edge -> new EdgeExport(edge.from(), edge.to(), edge.viaInterface() ? Boolean.TRUE : null))
                .toList(),
            view.steps().isEmpty() ? null : view.steps().stream()
                .map(step -> new StepExport(step.from(), step.method(), step.to(), step.called(),
                    step.line() > 0 ? step.line() : null)).toList());
    }

    private static ParticipantExport participant(final Participant participant) {
        return new ParticipantExport(participant.type().qualifiedName(), participant.layer().name(),
            participant.part() == null ? null : participant.part().name(), participant.reach().name());
    }

    private static AggregateExport aggregate(final AggregateAccess aggregate) {
        return new AggregateExport(aggregate.aggregate().qualifiedName(), aggregate.access().name());
    }

    private static EndpointExport endpoint(final Endpoint endpoint) {
        return new EndpointExport(endpoint.kind().name(), endpoint.name(), endpoint.detail(),
            endpoint.access().name(), endpoint.configured() ? "configuration" : null, endpoint.contractChannel(),
            endpoint.uses().stream().map(Enum::name).toList());
    }

    private static OpenEndExport openEnd(final OpenEnd open) {
        return new OpenEndExport(open.at().qualifiedName(), open.reason().name());
    }

    private static ContinuationExport continuation(final Continuation continuation) {
        return new ContinuationExport(continuation.application(), continuation.via(),
            continuation.certainty().name(), continuation.views().stream().map(UseCasesExport::view).toList());
    }

    private static String name(final TypeRef type) {
        return type == null ? null : type.qualifiedName();
    }

    /**
     * One use case.
     *
     * @param entry         qualified name of the entry
     * @param entryKind     kind of the entry
     * @param channel       channel of a receiver of messages; left out otherwise
     * @param operations    operations of the callers that start it; left out if none are known
     * @param input         command or query; left out if none
     * @param kind          reading, writing or unknown
     * @param participants  participants per layer
     * @param aggregates    touched aggregates
     * @param endpoints     endpoints
     * @param openEnds      open ends
     * @param continuations continuations in other applications; left out if none
     * @param edges         calls between participants and to endpoints; left out if none
     * @param steps         the calls that make the edges, with method and line; left out if none
     */
    @JsonPropertyOrder({"entry", "entryKind", "channel", "operations", "input", "kind", "participants",
        "aggregates", "endpoints", "openEnds", "continuations", "edges", "steps"})
    record UseCaseExport(String entry, String entryKind, @JsonInclude(JsonInclude.Include.NON_NULL) String channel,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<String> operations,
            @JsonInclude(JsonInclude.Include.NON_NULL) String input, String kind,
            List<ParticipantExport> participants, List<AggregateExport> aggregates, List<EndpointExport> endpoints,
            List<OpenEndExport> openEnds, @JsonInclude(JsonInclude.Include.NON_NULL)
            List<ContinuationExport> continuations,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<EdgeExport> edges,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<StepExport> steps) {
    }

    /**
     * A call between participants or to an endpoint.
     *
     * @param from         qualified name of the caller
     * @param to           qualified name of the callee or id of an endpoint ({@code KIND:name})
     * @param viaInterface {@code true} if it reaches one of several implementations; left out otherwise
     */
    @JsonPropertyOrder({"from", "to", "viaInterface"})
    record EdgeExport(String from, String to, @JsonInclude(JsonInclude.Include.NON_NULL) Boolean viaInterface) {
    }

    /**
     * A call that makes an edge.
     *
     * @param from   qualified name of the calling type
     * @param method calling method
     * @param to     qualified name of the called type
     * @param called called method
     * @param line   source line of the call; left out if the class names no lines
     */
    @JsonPropertyOrder({"from", "method", "to", "called", "line"})
    record StepExport(String from, String method, String to, String called,
            @JsonInclude(JsonInclude.Include.NON_NULL) Integer line) {
    }

    /**
     * A participant.
     *
     * @param type  qualified name
     * @param layer layer of the view
     * @param part  part of a partitioned application; left out without parts
     * @param reach how it is reached
     */
    @JsonPropertyOrder({"type", "layer", "part", "reach"})
    record ParticipantExport(String type, String layer, @JsonInclude(JsonInclude.Include.NON_NULL) String part,
            String reach) {
    }

    /**
     * A touched aggregate.
     *
     * @param aggregate qualified name of the root
     * @param access    reading or writing
     */
    @JsonPropertyOrder({"aggregate", "access"})
    record AggregateExport(String aggregate, String access) {
    }

    /**
     * An endpoint.
     *
     * @param kind   kind
     * @param name   name
     * @param detail detail; left out if none
     * @param access       access
     * @param accessSource  {@code configuration} if the access is set in the configuration; left out if derived
     * @param contractChannel the contract channel a channel is assigned to; left out without assignment
     * @param uses         what the use case does with the entries of a table; left out if the names tell nothing
     */
    @JsonPropertyOrder({"kind", "name", "detail", "access", "accessSource", "contractChannel", "uses"})
    record EndpointExport(String kind, String name, @JsonInclude(JsonInclude.Include.NON_NULL) String detail,
            String access, @JsonInclude(JsonInclude.Include.NON_NULL) String accessSource,
            @JsonInclude(JsonInclude.Include.NON_NULL) String contractChannel,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uses) {
    }

    /**
     * A path of handovers over tables to a channel.
     *
     * @param channel   the channel
     * @param sender    the use case that sends to it
     * @param triggers  the use cases the path starts at; left out if it only runs in a circle
     * @param handovers the handovers, from the sender backwards
     * @param messageTypes own types the writers serialise before they write the tables; left out without any
     */
    @JsonPropertyOrder({"channel", "sender", "triggers", "handovers", "messageTypes"})
    record HandoverPathExport(String channel, String sender,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> triggers, List<HandoverExport> handovers,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> messageTypes) {
    }

    /**
     * A table between two use cases.
     *
     * @param table  the table
     * @param writer the use case that adds the entries
     * @param reader the use case that reads them and writes on
     */
    @JsonPropertyOrder({"table", "writer", "reader"})
    record HandoverExport(String table, String writer, String reader) {
    }

    /**
     * Exports the paths of handovers.
     *
     * @param paths the paths
     * @return the exported paths; {@code null} without any
     */
    static List<HandoverPathExport> paths(final List<HandoverDerivation.HandoverPath> paths) {
        return paths.isEmpty() ? null : paths.stream().map(path -> new HandoverPathExport(path.channel(),
            path.sender().type().qualifiedName(), path.triggers().stream()
                .map(trigger -> trigger.type().qualifiedName()).toList(), path.handovers().stream()
                .map(handover -> new HandoverExport(handover.table(), handover.writer().type().qualifiedName(),
                    handover.reader().type().qualifiedName())).toList(), path.messageTypes().stream()
                .map(TypeRef::qualifiedName).toList())).toList();
    }

    /**
     * An open end.
     *
     * @param at     qualified name of the type where the chain ends
     * @param reason why
     */
    @JsonPropertyOrder({"at", "reason"})
    record OpenEndExport(String at, String reason) {
    }

    /**
     * A continuation in another application.
     *
     * @param application name of the application
     * @param via         client or channel
     * @param certainty   certain, possible or asynchronous
     * @param useCases    the use cases started there
     */
    @JsonPropertyOrder({"application", "via", "certainty", "useCases"})
    record ContinuationExport(String application, String via, String certainty, List<UseCaseExport> useCases) {
    }
}
