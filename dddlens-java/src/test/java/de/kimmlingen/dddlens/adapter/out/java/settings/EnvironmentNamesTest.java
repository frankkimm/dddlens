package de.kimmlingen.dddlens.adapter.out.java.settings;

import de.kimmlingen.dddlens.adapter.out.java.JavaLanguageExtension;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EnvironmentNamesTest {

    @Test
    @DisplayName("names the variables of a Quarkus key in the order of MicroProfile Config")
    void shouldNameTheVariablesOfAQuarkusKey() {
        assertThat(EnvironmentNames.of("quarkus.oidc.auth-server-url")).containsExactly(
            "quarkus.oidc.auth-server-url", "quarkus_oidc_auth_server_url", "QUARKUS_OIDC_AUTH_SERVER_URL",
            "QUARKUS_OIDC_AUTHSERVERURL");
        assertThat(EnvironmentNames.of("shipments.queue")).containsExactly("shipments.queue", "shipments_queue",
            "SHIPMENTS_QUEUE");
    }

    @Test
    @DisplayName("turns quoted segments and indexes into doubled underscores")
    void shouldTurnQuotesAndIndexesIntoUnderscores() {
        assertThat(EnvironmentNames.of("quarkus.datasource.\"orders\".jdbc.url"))
            .contains("QUARKUS_DATASOURCE__ORDERS__JDBC_URL");
        assertThat(EnvironmentNames.of("app.tenant[17].url")).contains("APP_TENANT_17__URL", "APP_TENANT_17_URL");
        assertThat(EnvironmentNames.of("my.list[0]")).contains("MY_LIST_0_", "MY_LIST_0");
    }

    @Test
    @DisplayName("names the variables of a Spring key with relaxed binding")
    void shouldNameTheVariablesOfASpringKey() {
        assertThat(EnvironmentNames.of("spring.main.log-startup-info")).contains("SPRING_MAIN_LOGSTARTUPINFO");
        assertThat(EnvironmentNames.of("my.service[0].other")).contains("MY_SERVICE_0_OTHER");
    }

    @Test
    @DisplayName("names nothing for an empty key and answers through the language")
    void shouldNameNothingForAnEmptyKey() {
        assertThat(EnvironmentNames.of(null)).isEmpty();
        assertThat(EnvironmentNames.of(" ")).isEmpty();
        assertThat(new JavaLanguageExtension().environmentNames("a.b")).containsExactly("a.b", "a_b", "A_B");
    }
}
