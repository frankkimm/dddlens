package de.kimmlingen.dddlens.adapter.out.profiles;

import de.kimmlingen.dddlens.domain.module.TechnologyHints;

/**
 * Hints of the usual Java technologies, as the language Java gives them in a run, for the tests of the profiles.
 */
public final class ProfileTestHints {

    /** Inbound annotations, services, persistence packages and framework packages of Spring, Jakarta and others. */
    public static final TechnologyHints JAVA = TechnologyHints.builder()
        .http("jakarta.ws.rs.Path", "javax.ws.rs.Path", "org.springframework.web.bind.annotation.RestController",
            "org.springframework.stereotype.Controller")
        .inbound("org.springframework.web.bind.annotation.RequestMapping", "picocli.CommandLine$Command",
            "org.apache.maven.plugins.annotations.Mojo")
        .services("org.springframework.stereotype.Service", "jakarta.enterprise.context.ApplicationScoped",
            "javax.enterprise.context.ApplicationScoped", "jakarta.ejb.Stateless", "javax.ejb.Stateless")
        .persistence("jakarta.persistence.", "javax.persistence.").markers("org.jmolecules.")
        .frameworks("jakarta.", "javax.persistence.", "javax.ws.", "javax.inject.", "javax.enterprise.",
            "javax.validation.", "javax.ejb.", "org.springframework.", "io.quarkus.", "io.micronaut.", "org.hibernate.",
            "com.fasterxml.jackson.", "org.mapstruct.", "org.eclipse.microprofile.")
        .build();

    private ProfileTestHints() {
    }
}
