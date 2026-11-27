package de.kimmlingen.dddlens.domain.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("FailureChain")
class FailureChainTest {

    @Test
    @DisplayName("describes a single error with type and message")
    void shouldDescribeSingleError() {
        assertThat(FailureChain.describe(new IllegalStateException("broken")))
            .isEqualTo("IllegalStateException: broken");
    }

    @Test
    @DisplayName("lists the causes, outermost first")
    void shouldListCauses() {
        final Throwable error = new IllegalStateException("outer",
            new IllegalArgumentException("middle", new UnsupportedOperationException("inner")));

        assertThat(FailureChain.describe(error)).isEqualTo("IllegalStateException: outer"
            + " <- IllegalArgumentException: middle <- UnsupportedOperationException: inner");
    }

    @Test
    @DisplayName("stops at an error that is its own cause")
    void shouldStopAtSelfReference() {
        final Throwable error = new SelfCaused("loop");

        assertThat(FailureChain.describe(error)).isEqualTo("SelfCaused: loop");
    }

    @Test
    @DisplayName("replaces line breaks and keeps a missing message visible")
    void shouldReplaceLineBreaks() {
        assertThat(FailureChain.describe(new IllegalStateException("first\r\nsecond")))
            .isEqualTo("IllegalStateException: first  second");
        assertThat(FailureChain.describe(new IllegalStateException())).isEqualTo("IllegalStateException: null");
    }

    @Test
    @DisplayName("is empty without an error")
    void shouldBeEmptyWithoutError() {
        assertThat(FailureChain.describe(null)).isEmpty();
    }

    private static final class SelfCaused extends RuntimeException {

        private static final long serialVersionUID = 1L;

        SelfCaused(final String message) {
            super(message);
        }

        @Override
        public synchronized Throwable getCause() {
            return this;
        }
    }
}
