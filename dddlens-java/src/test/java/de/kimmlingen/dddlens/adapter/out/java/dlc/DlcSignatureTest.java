package de.kimmlingen.dddlens.adapter.out.java.dlc;

import io.domainlifecycles.mirror.api.AssertedContainableTypeMirror;
import io.domainlifecycles.mirror.api.MethodMirror;
import io.domainlifecycles.mirror.api.ParamMirror;
import io.domainlifecycles.staticanalysis.DomainMethod;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Signatures of methods of the DomainLifeCycles analysis")
class DlcSignatureTest {

    private static final String UNIT = "com.example.Unit";

    @Test
    @DisplayName("tell overloads apart that take the same type in different containers")
    void shouldTellContainersApart() {
        final String list = DlcSequenceDiagramAdapter.signature(method("java.util.List"));
        final String optional = DlcSequenceDiagramAdapter.signature(method("java.util.Optional"));

        assertThat(list).isEqualTo("enrich(java.util.List<com.example.Unit>)");
        assertThat(optional).isEqualTo("enrich(java.util.Optional<com.example.Unit>)");
        assertThat(DlcSequenceDiagramAdapter.signature(method(null))).isEqualTo("enrich(com.example.Unit)");
    }

    private static DomainMethod method(final String container) {
        final AssertedContainableTypeMirror type = proxy(AssertedContainableTypeMirror.class, Map.of(
            "getTypeName", UNIT, "getContainerTypeName", Optional.ofNullable(container)));
        final ParamMirror parameter = proxy(ParamMirror.class, Map.of("getType", type));
        final MethodMirror mirror = proxy(MethodMirror.class, Map.of("getName", "enrich", "getParameters",
            List.of(parameter)));
        return new DomainMethod("com.example.Service", mirror);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(final Class<T> type, final Map<String, Object> answers) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (instance, method, args) -> {
            if (answers.containsKey(method.getName())) {
                return answers.get(method.getName());
            }
            if ("toString".equals(method.getName())) {
                return type.getSimpleName();
            }
            if ("hashCode".equals(method.getName())) {
                return System.identityHashCode(instance);
            }
            if ("equals".equals(method.getName())) {
                return instance == args[0];
            }
            return null;
        });
    }
}
