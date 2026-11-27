package de.kimmlingen.dddlens.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class PackagePatternTest {

    @ParameterizedTest(name = "{0} matches {1}: {2}")
    @CsvSource({
        "com.example.domain, com.example.domain, true",
        "com.example.domain, com.example.domain.sub, false",
        "com.example.domain.., com.example.domain, true",
        "com.example.domain.., com.example.domain.sub.deep, true",
        "com.example.domain.., com.example.domainx, false",
        "..mapper.., com.example.app.mapper, true",
        "..mapper.., com.example.app.mapper.inner, true",
        "..mapper.., com.example.app.mappers, false",
        "com.example..dto.., com.example.app.port.dto, true",
        "com.example..dto.., com.example.dto, true",
        "com.example..dto.., com.other.dto, false"
    })
    void shouldMatchWithArchUnitSemantics(final String pattern, final String packageName, final boolean expected) {
        assertThat(new PackagePattern(pattern).matches(packageName)).isEqualTo(expected);
    }

    @ParameterizedTest(name = "{1} relative to {0} is {2}")
    @CsvSource({
        "com.example, domain.., com.example.domain..",
        "com.example, ..mapper.., ..mapper..",
        "com.example, com.example.domain, com.example.domain",
        "'', domain, domain"
    })
    void shouldResolveRelativePatterns(final String base, final String pattern, final String expected) {
        assertThat(PackagePattern.relativeTo(base, pattern).expression()).isEqualTo(expected);
    }
}
