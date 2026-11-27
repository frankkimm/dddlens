package de.kimmlingen.dddlens.domain.context;

import de.kimmlingen.dddlens.domain.system.ExternalSystem;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ApplicationParticipant;
import de.kimmlingen.dddlens.domain.system.SystemParticipant.ExternalParticipant;
import de.kimmlingen.dddlens.domain.system.SystemStatus;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@DisplayName("Values of bounded contexts and classifications")
class ContextValuesTest {

    @Test
    @DisplayName("reads classifications and states by their names in files")
    void shouldReadNames() {
        assertThat(Classification.ofFileName(" Core ")).contains(Classification.CORE);
        assertThat(Classification.ofFileName("central")).isEmpty();
        assertThat(Classification.ofFileName(null)).isEmpty();
        assertThat(Classification.fileNames()).isEqualTo("core, supporting, generic");
        assertThat(SystemStatus.ofFileName("PLANNED")).contains(SystemStatus.PLANNED);
        assertThat(SystemStatus.ofFileName(null)).isEmpty();
        assertThat(SystemStatus.ofFileName("someday")).isEmpty();
        assertThat(SystemStatus.fileNames()).isEqualTo("active, planned");
    }

    @Test
    @DisplayName("gives an application without declared parts one implicit bounded context with its classification")
    void shouldCreateImplicitBoundedContext() {
        final ApplicationParticipant plain = new ApplicationParticipant("order", null, null, null);
        final ApplicationParticipant core = new ApplicationParticipant("order", null, null, null,
            Classification.CORE, List.of());

        assertThat(plain.boundedContexts()).containsExactly(BoundedContext.implicit("order", null));
        assertThat(plain.framed()).isFalse();
        assertThat(core.boundedContexts().getFirst().classification()).isEqualTo(Classification.CORE);
        assertThat(core.boundedContexts().getFirst().implicit()).isTrue();
        assertThat(new ApplicationParticipant("shop", null, null, null, null, List.of(
            new BoundedContext("Ordering", false, null, false), new BoundedContext("Billing", false, null, false)))
            .framed()).isTrue();
        assertThatIllegalArgumentException().isThrownBy(() -> new BoundedContext(" ", false, null, false));
    }

    @Test
    @DisplayName("derives identifier and abbreviation of a part from its name and checks the name")
    void shouldDescribeParts() {
        final Partition holidays = new Partition("Working days (Holidays)", " ", false, null, null, false);

        assertThat(holidays.fileId()).isEqualTo("Working-days-Holidays");
        assertThat(holidays.abbreviation()).isEqualTo("working-days-holidays");
        assertThat(holidays.description()).isNull();
        assertThat(holidays.effectiveClassification(Classification.CORE)).isEqualTo(Classification.CORE);
        assertThat(new Partition("Zahlungsverkehr", null, false, Classification.GENERIC, "zv", false)
            .effectiveClassification(Classification.CORE)).isEqualTo(Classification.GENERIC);
        assertThatIllegalArgumentException().isThrownBy(() -> new Partition("Orders/Billing", null, false, null,
            null, false));
    }

    @Test
    @DisplayName("keeps external systems active unless planned and passes their classification on")
    void shouldDescribeExternalSystems() {
        final ExternalSystem bank = new ExternalSystem("bank", ExternalSystem.Kind.PARTNER, null);
        final ExternalSystem registry = new ExternalSystem("registry", ExternalSystem.Kind.PARTNER, null,
            Classification.GENERIC, SystemStatus.PLANNED);

        assertThat(bank.status()).isEqualTo(SystemStatus.ACTIVE);
        assertThat(bank.planned()).isFalse();
        assertThat(new ExternalSystem("x", ExternalSystem.Kind.FRONTEND, null, null, null).status())
            .isEqualTo(SystemStatus.ACTIVE);
        assertThat(registry.planned()).isTrue();
        assertThat(new ExternalParticipant(registry).classification()).isEqualTo(Classification.GENERIC);
    }
}
