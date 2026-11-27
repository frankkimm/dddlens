package de.kimmlingen.dddlens.adapter.out.json;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.usecase.AggregateAccess;
import de.kimmlingen.dddlens.domain.usecase.Continuation;
import de.kimmlingen.dddlens.domain.usecase.Endpoint;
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
                .map(UseCasesExport::continuation).toList());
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
            endpoint.access().name(), endpoint.configured() ? "configuration" : null);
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
     */
    @JsonPropertyOrder({"entry", "entryKind", "channel", "operations", "input", "kind", "participants",
        "aggregates", "endpoints", "openEnds", "continuations"})
    record UseCaseExport(String entry, String entryKind, @JsonInclude(JsonInclude.Include.NON_NULL) String channel,
            @JsonInclude(JsonInclude.Include.NON_NULL) List<String> operations,
            @JsonInclude(JsonInclude.Include.NON_NULL) String input, String kind,
            List<ParticipantExport> participants, List<AggregateExport> aggregates, List<EndpointExport> endpoints,
            List<OpenEndExport> openEnds, @JsonInclude(JsonInclude.Include.NON_NULL)
            List<ContinuationExport> continuations) {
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
     */
    @JsonPropertyOrder({"kind", "name", "detail", "access", "accessSource"})
    record EndpointExport(String kind, String name, @JsonInclude(JsonInclude.Include.NON_NULL) String detail,
            String access, @JsonInclude(JsonInclude.Include.NON_NULL) String accessSource) {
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
