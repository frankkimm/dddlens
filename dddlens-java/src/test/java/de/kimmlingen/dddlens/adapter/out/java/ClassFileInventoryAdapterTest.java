package de.kimmlingen.dddlens.adapter.out.java;

import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureOrder;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureOrderId;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureOrderLine;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureRepository;
import de.kimmlingen.dddlens.adapter.out.java.fixture.FixtureTotals;
import de.kimmlingen.dddlens.application.rolemodel.model.AnalysisInput;
import de.kimmlingen.dddlens.application.workspace.model.WorkProgress;
import de.kimmlingen.dddlens.domain.model.CallSite;
import de.kimmlingen.dddlens.domain.model.Cardinality;
import de.kimmlingen.dddlens.domain.model.FieldInfo;
import de.kimmlingen.dddlens.domain.model.TypeKind;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("ClassFileInventoryAdapter")
class ClassFileInventoryAdapterTest {

    @Test
    @DisplayName("nennt jede Klasse, bevor sie gelesen wird, und endet mit der Gesamtzahl")
    void shouldCountTheClassesRead() throws URISyntaxException {
        final Path classes = Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        final List<String> items = new ArrayList<>();
        final int[] last = new int[2];

        WorkProgress.with((done, total, item) -> {
            items.add(item);
            last[0] = done;
            last[1] = total;
        }, () -> new ClassFileInventoryAdapter().read(new AnalysisInput(List.of(classes), List.of())));

        assertThat(items).contains("FixtureOrder");
        assertThat(last[0]).isEqualTo(last[1]).isPositive();
        assertThat(items.getLast()).isNull();
    }

    @Test
    @DisplayName("reads kinds, supertypes with type arguments, fields with cardinality and methods with their calls")
    void shouldReadTypes() throws URISyntaxException {
        final Path classes = Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());

        final var inventory = new ClassFileInventoryAdapter().read(new AnalysisInput(List.of(classes), List.of()));

        final var order = inventory.types().get(ref(FixtureOrder.class));
        assertThat(order.kind()).isEqualTo(TypeKind.CLASS);
        assertThat(order.fields()).extracting(FieldInfo::name, FieldInfo::type, FieldInfo::cardinality)
            .containsExactly(
                tuple("id", ref(FixtureOrderId.class), Cardinality.ONE),
                tuple("lines", ref(FixtureOrderLine.class), Cardinality.MANY),
                tuple("note", TypeRef.of("java.lang.String"), Cardinality.OPTIONAL));
        assertThat(order.methods()).extracting(method -> method.name()).contains("addLine");
        assertThat(order.methods()).filteredOn(method -> method.name().equals("addLine")).singleElement()
            .satisfies(method -> assertThat(method.calls()).contains(
                new CallSite(TypeRef.of("java.util.List"), "size"), new CallSite(TypeRef.of("java.util.List"), "add")));
        assertThat(order.methods()).filteredOn(method -> method.name().equals("total")).singleElement()
            .satisfies(method -> assertThat(method.calls()).as("calls inside the lambda count for total")
                .contains(new CallSite(TypeRef.of("java.util.List"), "stream"),
                    new CallSite(ref(FixtureOrderLine.class), "amount")));

        assertThat(inventory.types().get(ref(FixtureOrderId.class)).kind()).isEqualTo(TypeKind.RECORD);
        assertThat(inventory.types().get(ref(FixtureTotals.class)).methods())
            .filteredOn(method -> method.name().equals("count")).singleElement()
            .satisfies(method -> assertThat(method.calls()).as("records keep the calls of their methods")
                .contains(new CallSite(TypeRef.of("java.util.List"), "size")));
        final var repository = inventory.types().get(ref(FixtureRepository.class));
        assertThat(repository.kind()).isEqualTo(TypeKind.INTERFACE);
        assertThat(repository.supertypeArguments()).containsEntry(TypeRef.of("java.util.function.Function"),
            List.of(ref(FixtureOrderId.class), ref(FixtureOrder.class)));
        assertThat(inventory.types().keySet()).noneMatch(type -> type.qualifiedName().contains("$1"));
    }

    @Test
    @DisplayName("keeps the source line of each call, also of a call inside a lambda")
    void shouldKeepLinesOfCalls() throws URISyntaxException, IOException {
        final Path classes = Path.of(FixtureOrder.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        final List<String> source = Files.readAllLines(Path.of("src/test/java",
            FixtureOrder.class.getName().replace('.', '/') + ".java"));

        final var order = new ClassFileInventoryAdapter().read(new AnalysisInput(List.of(classes), List.of())).types()
            .get(ref(FixtureOrder.class));

        final var addLine = order.methods().stream().filter(method -> method.name().equals("addLine")).findFirst()
            .orElseThrow();
        final CallSite add = addLine.calls().stream().filter(call -> call.method().equals("add")).findFirst()
            .orElseThrow();
        assertThat(addLine.lineOf(add)).contains(lineOf(source, "lines.add(line)"));
        final var total = order.methods().stream().filter(method -> method.name().equals("total")).findFirst()
            .orElseThrow();
        final CallSite amount = total.calls().stream().filter(call -> call.method().equals("amount")).findFirst()
            .orElseThrow();
        assertThat(total.lineOf(amount)).as("the line of the lambda body").contains(lineOf(source, "line.amount()"));
    }

    private static int lineOf(final List<String> source, final String text) {
        for (int index = 0; index < source.size(); index++) {
            if (source.get(index).contains(text)) {
                return index + 1;
            }
        }
        throw new AssertionError("no line with " + text);
    }

    @Test
    @DisplayName("follows a call through a synthetic access method to the member it reaches, as javac calls it")
    void shouldCallThroughAccessMethods() {
        final CallSite applyTo = new CallSite(TypeRef.of("demo.Outer$Inner"), "applyTo", List.of());
        final CallSite accessor = new CallSite(TypeRef.of("demo.Outer$Inner"), "access$0", List.of());
        final CallSite other = new CallSite(TypeRef.of("java.util.List"), "size", List.of());
        final var inner = new ClassFileInventoryAdapter.ClassFileFacts(
            Map.of("access$0(Ldemo/Outer$Inner;)V", List.of(applyTo), "applyTo()V", List.of(other)), Map.of(),
            List.of());
        final var outer = new ClassFileInventoryAdapter.ClassFileFacts(
            Map.of("enrich()V", List.of(accessor, other)), Map.of(), List.of());

        final var accessors = ClassFileInventoryAdapter.accessors(Map.of("demo.Outer$Inner", inner,
            "demo.Outer", outer));

        assertThat(outer.through(accessors).calls().get("enrich()V")).containsExactly(applyTo, other);
        assertThat(outer.through(Map.of())).isSameAs(outer);
    }

    private static TypeRef ref(final Class<?> type) {
        return TypeRef.of(type.getName());
    }
}
