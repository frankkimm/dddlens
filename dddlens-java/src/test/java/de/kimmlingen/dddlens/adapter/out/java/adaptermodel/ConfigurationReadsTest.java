package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import static org.assertj.core.api.Assertions.assertThat;

import de.kimmlingen.dddlens.domain.adapter.ConfigurationRead;
import java.io.IOException;
import java.util.List;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.pool.TypePool;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Keys of the configuration the code reads")
class ConfigurationReadsTest {

    private static CodeTypes code;

    private static JavaTechnologies technologies;

    /** A model generated during the build; the pool of the test does not have it. */
    static final class GeneratedModel {
    }

    /** A class that reads a key and receives a body whose type the analysis lacks. */
    static final class Receiver {

        /**
         * Creates the receiver.
         *
         * @param url the address of the partner
         */
        Receiver(@ConfigProperty(name = "partner.url", defaultValue = "http://partner") final String url) {
        }

        /**
         * Receives a body.
         *
         * @param model the body
         */
        @SuppressWarnings("unused")
        void receive(@Deprecated final GeneratedModel model) {
        }
    }

    @BeforeAll
    static void open() {
        code = SystemFixtureTypes.open();
        technologies = new JavaTechnologies(JavaTechnologies.shipped(), code, new CallSiteCache(code), "", List.of());
    }

    @AfterAll
    static void close() {
        code.close();
    }

    @Test
    @DisplayName("reads the key and skips a parameter whose type is missing from the class path")
    void shouldSkipParametersOfMissingTypes() throws IOException {
        final ClassFileLocator system = ClassFileLocator.ForClassLoader.of(ConfigurationReadsTest.class
            .getClassLoader());
        final ClassFileLocator withoutModel = new ClassFileLocator() {

            @Override
            public Resolution locate(final String name) throws IOException {
                return name.equals(GeneratedModel.class.getName()) ? new Resolution.Illegal(name)
                    : system.locate(name);
            }

            @Override
            public void close() {
                // nothing to release
            }
        };
        final TypeDescription receiver = new TypePool.Default(new TypePool.CacheProvider.Simple(), withoutModel,
            TypePool.Default.ReaderMode.FAST).describe(Receiver.class.getName()).resolve();

        assertThat(technologies.configurationReads(receiver)).extracting(ConfigurationRead::key,
            ConfigurationRead::codeDefault).containsExactly(org.assertj.core.groups.Tuple.tuple("partner.url",
                "http://partner"));
    }
}
