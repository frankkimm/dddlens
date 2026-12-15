package de.kimmlingen.dddlens.domain.system;

import de.kimmlingen.dddlens.domain.api.ApiSpecification;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * A specification of HTTP operations as contract of the system: who names it, which applications offer its
 * operations, who uses them and where the code deviates from it.
 *
 * @param specification the specification
 * @param origins       where it was named, sorted
 * @param providers     the applications that offer it, sorted by name
 * @param users         the participants that use it, sorted
 * @param deviations    where the code deviates, sorted
 */
public record ApiContract(ApiSpecification specification, List<ContractOrigin> origins,
        List<ContractProvider> providers, List<ContractUser> users, List<ContractDeviation> deviations)
        implements Comparable<ApiContract> {

    private static final Comparator<ApiContract> ORDER = Comparator.comparing(ApiContract::name)
        .thenComparing(contract -> contract.specification().source());

    /**
     * Validates, copies and sorts.
     *
     * @param specification not {@code null}
     * @param origins       {@code null} becomes empty
     * @param providers     {@code null} becomes empty
     * @param users         {@code null} becomes empty
     * @param deviations    {@code null} becomes empty
     */
    public ApiContract {
        Objects.requireNonNull(specification, "specification");
        origins = origins == null ? List.of() : origins.stream().distinct().sorted().toList();
        providers = providers == null ? List.of() : providers.stream()
            .sorted(Comparator.comparing(ContractProvider::application)).toList();
        users = users == null ? List.of() : users.stream().distinct().sorted().toList();
        deviations = deviations == null ? List.of() : deviations.stream().distinct().sorted().toList();
    }

    /**
     * The name of the specification, as the pages of specifications show it.
     *
     * @return the name
     */
    public String name() {
        return specification.name();
    }

    /**
     * The provider of the given name.
     *
     * @param application the application
     * @return the provider, if it is one
     */
    public java.util.Optional<ContractProvider> provider(final String application) {
        return providers.stream().filter(provider -> provider.application().equals(application)).findFirst();
    }

    /**
     * {@inheritDoc}.
     */
    @Override
    public int compareTo(final ApiContract other) {
        return ORDER.compare(this, other);
    }
}
