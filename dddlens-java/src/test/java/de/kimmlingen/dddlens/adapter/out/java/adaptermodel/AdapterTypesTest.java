package de.kimmlingen.dddlens.adapter.out.java.adaptermodel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.pool.TypePool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Typen in Signaturen, die die Analyse nicht auflösen kann")
class AdapterTypesTest {

    /** A model generated during the build; the pool of the test does not have it. */
    static final class GeneratedModel {
    }

    /** A client whose signature names the generated model. */
    interface Client {

        /**
         * Sends the model.
         *
         * @param model the model
         * @param id    an identifier
         * @return the model sent
         */
        GeneratedModel send(GeneratedModel model, String id);
    }

    private static MethodDescription send() throws IOException {
        final String name = Client.class.getName();
        try (InputStream in = AdapterTypesTest.class.getResourceAsStream("AdapterTypesTest$Client.class")) {
            final ClassFileLocator only = ClassFileLocator.Simple.of(name, in.readAllBytes());
            final TypeDescription client = new TypePool.Default(new TypePool.CacheProvider.Simple(), only,
                TypePool.Default.ReaderMode.FAST).describe(name).resolve();
            return client.getDeclaredMethods().filter(method -> method.getName().equals("send")).getOnly();
        }
    }

    @Test
    @DisplayName("liefert für einen nicht auflösbaren Typ null und seinen Namen")
    void shouldTolerateTypesTheAnalysisLacks() throws IOException {
        final MethodDescription send = send();

        assertThatThrownBy(() -> send.getParameters().getFirst().getType().asErasure().getName())
            .isInstanceOf(IllegalStateException.class);
        assertThat(AdapterTypes.type(send.getParameters().getFirst())).isNull();
        assertThat(AdapterTypes.returnType(send)).isNull();
        assertThat(AdapterTypes.rendered(send.getParameters().getFirst()::getType))
            .isEqualTo("AdapterTypesTest$GeneratedModel");
        assertThat(AdapterTypes.rendered(send::getReturnType)).isEqualTo("AdapterTypesTest$GeneratedModel");
    }
}
