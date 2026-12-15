package de.kimmlingen.dddlens.domain.documentation;

import de.kimmlingen.dddlens.domain.source.SourceRef;
import de.kimmlingen.dddlens.domain.system.ApiContract;
import de.kimmlingen.dddlens.domain.system.ContractDeviation;
import de.kimmlingen.dddlens.domain.system.ContractUser;
import de.kimmlingen.dddlens.domain.system.SystemModel;
import de.kimmlingen.dddlens.domain.system.UseVia;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The section of the system page with the specifications of HTTP operations as contracts: per specification the
 * applications that provide it, the participants that use it, those the workspace names marked, and the deviations
 * of the code, counted per application. The specification links to its file.
 */
final class ApiContractSection {

    private ApiContractSection() {
    }

    /**
     * Builds the section.
     *
     * @param system the system
     * @return the section; empty without contracts
     */
    static Optional<Section> of(final SystemModel system) {
        final List<List<Cell>> rows = new ArrayList<>();
        for (final ApiContract contract : system.apiContracts()) {
            rows.add(List.of(specification(contract),
                Cell.joined(contract.providers().stream().map(provider -> provider.declared()
                    ? Cell.of(TextKey.USER_DECLARED, provider.application()) : Cell.of(provider.application()))
                    .toList()),
                Cell.joined(contract.users().stream().map(ApiContractSection::user).distinct().toList()),
                Cell.joined(deviations(contract))));
        }
        return Block.Table.of(List.of(Text.of(TextKey.COL_SPECIFICATION), Text.of(TextKey.COL_PROVIDERS),
            Text.of(TextKey.COL_USERS), Text.of(TextKey.COL_DEVIATIONS)), rows)
            .flatMap(table -> Section.of(SectionId.API_CONTRACTS, List.of(table), List.of()));
    }

    /** The name of the specification, linked to its file or address. */
    private static Cell specification(final ApiContract contract) {
        final String source = contract.specification().source();
        final Cell name = Cell.of(contract.name());
        if (source.contains("://")) {
            return source.startsWith("http") ? name.linked(source) : name;
        }
        return source.isBlank() || source.contains(":") && !source.matches("^[A-Za-z]:[\\\\/].*") ? name
            : name.linked(SourceRef.file(source, 0).link());
    }

    /** A user: the participant, with how it uses the contract, marked if the workspace names it. */
    private static Cell user(final ContractUser user) {
        final String shown = user.via() instanceof UseVia.Client || user.via() instanceof UseVia.ProcessStep
            ? user.participant() + " (" + user.via().shown() + ")" : user.participant();
        if (!user.declared()) {
            return Cell.of(shown);
        }
        return user.via() instanceof UseVia.Declaration ? Cell.of(TextKey.USER_DECLARED_WITHOUT_CLIENT, shown)
            : Cell.of(TextKey.USER_DECLARED, shown);
    }

    /** The deviations, counted per kind and application. */
    private static List<Cell> deviations(final ApiContract contract) {
        final Map<String, Integer> operations = new TreeMap<>();
        final Map<String, Integer> endpoints = new TreeMap<>();
        final List<Cell> result = new ArrayList<>();
        for (final ContractDeviation deviation : contract.deviations()) {
            switch (deviation.kind()) {
                case OPERATION_WITHOUT_ENDPOINT -> operations.merge(deviation.application(), 1, Integer::sum);
                case ENDPOINT_WITHOUT_CONTRACT -> endpoints.merge(deviation.application(), 1, Integer::sum);
                case UNUSED -> result.add(Cell.of(TextKey.DEVIATION_UNUSED));
                case CONSUMED_WITHOUT_CLIENT -> result.add(Cell.of(TextKey.DEVIATION_CONSUMED_WITHOUT_CLIENT,
                    deviation.application()));
            }
        }
        operations.forEach((application, count) -> result.add(Cell.of(
            TextKey.DEVIATION_OPERATIONS_WITHOUT_ENDPOINT, application, String.valueOf(count))));
        endpoints.forEach((application, count) -> result.add(Cell.of(TextKey.DEVIATION_ENDPOINTS_WITHOUT_CONTRACT,
            application, String.valueOf(count))));
        return result;
    }
}
