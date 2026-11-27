package de.kimmlingen.dddlens.domain.model;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CallSite")
class CallSiteTest {

    private static final TypeRef SERVICE = TypeRef.of("com.example.application.OrderEnricher");
    private static final TypeRef LIST = TypeRef.of("java.util.List");
    private static final TypeRef OPTIONAL = TypeRef.of("java.util.Optional");
    private static final MethodInfo BY_LIST = new MethodInfo("enrich", List.of(LIST), TypeRef.of("void"), List.of());
    private static final MethodInfo BY_OPTIONAL = new MethodInfo("enrich", List.of(OPTIONAL), TypeRef.of("void"),
        List.of());

    @Test
    @DisplayName("tells the called overload by its parameter types, and takes every overload when they are unknown")
    void shouldTellTheCalledOverload() {
        final CallSite byList = new CallSite(SERVICE, "enrich", List.of(LIST));
        final CallSite unknown = new CallSite(SERVICE, "enrich");

        assertThat(byList.calls(BY_LIST)).isTrue();
        assertThat(byList.calls(BY_OPTIONAL)).isFalse();
        assertThat(unknown.calls(BY_LIST)).isTrue();
        assertThat(unknown.calls(BY_OPTIONAL)).isTrue();
        assertThat(byList.calls(new MethodInfo("other", List.of(LIST), TypeRef.of("void"), List.of()))).isFalse();
    }

    @Test
    @DisplayName("is equal to a call of the same method whatever its parameter types")
    void shouldCompareByOwnerAndName() {
        assertThat(new CallSite(SERVICE, "enrich", List.of(LIST))).isEqualTo(new CallSite(SERVICE, "enrich"))
            .hasSameHashCodeAs(new CallSite(SERVICE, "enrich", List.of(OPTIONAL)));
    }
}
