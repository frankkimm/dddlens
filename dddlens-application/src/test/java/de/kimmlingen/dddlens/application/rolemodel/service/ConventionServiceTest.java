package de.kimmlingen.dddlens.application.rolemodel.service;

import de.kimmlingen.dddlens.application.parts.model.PartitionsConfig;
import de.kimmlingen.dddlens.application.rolemodel.model.DddlensConfiguration;
import de.kimmlingen.dddlens.domain.context.PartitionKind;
import de.kimmlingen.dddlens.domain.convention.Convention;
import de.kimmlingen.dddlens.domain.convention.ConventionEntry;
import de.kimmlingen.dddlens.domain.convention.ConventionSettings;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import de.kimmlingen.dddlens.domain.module.TechnologyHints;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConventionService")
class ConventionServiceTest {

    private static final List<TypeRef> TYPES = List.of(TypeRef.of("com.example.adapter.mapper.OrderMapper"),
        TypeRef.of("com.example.security.Login"), TypeRef.of("com.example.generated.Api"),
        TypeRef.of("com.example.application.billing.port.in.PayUseCase"));

    private final ConventionService service = new ConventionService(TechnologyHints.builder().technical("generated")
        .build());

    @Test
    @DisplayName("ignores the concrete technical packages that hold types, also those of the technologies, and notes each")
    void shouldIgnoreTechnicalPackagesThatHoldTypes() {
        final ConventionService.Effective effective = service.apply(configuration(List.of(), null), TYPES);

        // concrete packages relative to the base package, so that a package name can be derived from each
        assertThat(effective.configuration().scope().ignorePackages()).containsExactly("adapter.mapper..",
            "security..", "generated..");
        assertThat(effective.entries()).extracting(ConventionEntry::convention).containsOnly(
            Convention.TECHNICAL_PACKAGES);
    }

    @Test
    @DisplayName("keeps a technical name that is the name of a part, and adds nothing the file says already")
    void shouldKeepPartsAndEntriesOfTheFile() {
        final DddlensConfiguration configuration = configuration(List.of(part("Security", List.of())), null)
            .withScope(new DddlensConfiguration.ScopeConfig(null, List.of("..mapper.."), null));

        final ConventionService.Effective effective = service.apply(configuration, TYPES);

        assertThat(effective.configuration().scope().ignorePackages()).containsExactly("..mapper..",
            "generated..");
    }

    @Test
    @DisplayName("gives a part without packages the package of its name and leaves parts with packages alone")
    void shouldGivePartsThePackageOfTheirName() {
        final ConventionService.Effective effective = service.apply(configuration(List.of(part("Billing", List.of()),
            part("Role model", List.of()), part("Orders", List.of("domain.order.."))), null), TYPES);

        assertThat(effective.configuration().partitions().entries()).extracting(
            PartitionsConfig.PartitionConfig::packages).containsExactly(List.of("..billing.."),
                List.of("..rolemodel.."), List.of("domain.order.."));
    }

    @Test
    @DisplayName("adds nothing for a convention the file switches off")
    void shouldRespectSwitchedOffConventions() {
        final DddlensConfiguration configuration = configuration(List.of(part("Billing", List.of())),
            new ConventionSettings(Set.of(Convention.TECHNICAL_PACKAGES, Convention.PARTITION_PACKAGES)));

        final ConventionService.Effective effective = service.apply(configuration, TYPES);

        assertThat(effective.configuration()).isSameAs(configuration);
        assertThat(effective.entries()).isEmpty();
    }

    private static PartitionsConfig.PartitionConfig part(final String name, final List<String> packages) {
        return new PartitionsConfig.PartitionConfig(name, null, false, null, null, packages, null, null, null, null);
    }

    private static DddlensConfiguration configuration(final List<PartitionsConfig.PartitionConfig> parts,
            final ConventionSettings conventions) {
        return new DddlensConfiguration(DddlensConfiguration.SUPPORTED_VERSION, "com.example", null, null, null, null,
            null, null, null, null, null, null, null, new PartitionsConfig(PartitionKind.AREA, parts, null, null,
                true), null, conventions);
    }
}
