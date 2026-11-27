package de.kimmlingen.dddlens.domain.analysis;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ConfidenceRule")
class ConfidenceRuleTest {

    private static final Evidence PACKAGE = Evidence.of(EvidenceKind.PACKAGE, "application.port.in..");
    private static final Evidence SUFFIX = Evidence.of(EvidenceKind.NAME_SUFFIX, "UseCase");
    private static final Evidence KIND = Evidence.of(EvidenceKind.TYPE_KIND, "interface");
    private static final Evidence SIGNATURE = Evidence.of(EvidenceKind.SIGNATURE, "single method");

    private final ConfidenceRule rule = new ConfidenceRule();

    @Test
    @DisplayName("a structural sign together with a further one gives high confidence")
    void shouldRateStrongAndFurtherSignHigh() {
        assertThat(rule.rate(List.of(SIGNATURE, PACKAGE))).isEqualTo(Confidence.HIGH);
    }

    @Test
    @DisplayName("package with name ending or kind gives medium confidence")
    void shouldRatePackageAndSuffixMedium() {
        assertThat(rule.rate(List.of(PACKAGE, SUFFIX))).isEqualTo(Confidence.MEDIUM);
        assertThat(rule.rate(List.of(PACKAGE, KIND))).isEqualTo(Confidence.MEDIUM);
    }

    @Test
    @DisplayName("a single sign gives low confidence, also a structural one and also when repeated")
    void shouldRateSingleSignLow() {
        assertThat(rule.rate(List.of(PACKAGE))).isEqualTo(Confidence.LOW);
        assertThat(rule.rate(List.of(SIGNATURE))).isEqualTo(Confidence.LOW);
        assertThat(rule.rate(List.of(SUFFIX, SUFFIX))).isEqualTo(Confidence.LOW);
    }

    @Test
    @DisplayName("without signs there is nothing to rate")
    void shouldRejectEmptySigns() {
        assertThatThrownBy(() -> rule.rate(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> rule.rate(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("confidences are ordered and name themselves in lower case")
    void shouldOrderConfidences() {
        assertThat(Confidence.LOW.min(Confidence.HIGH)).isEqualTo(Confidence.LOW);
        assertThat(Confidence.HIGH.min(Confidence.MEDIUM)).isEqualTo(Confidence.MEDIUM);
        assertThat(Confidence.HIGH.label()).isEqualTo("high");
        assertThat(AnalysisStatus.PARTIAL.label()).isEqualTo("partial");
    }
}
