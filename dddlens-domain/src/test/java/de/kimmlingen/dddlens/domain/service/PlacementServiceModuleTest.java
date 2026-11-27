package de.kimmlingen.dddlens.domain.service;

import de.kimmlingen.dddlens.domain.model.Layer;
import de.kimmlingen.dddlens.domain.model.ModuleRef;
import de.kimmlingen.dddlens.domain.model.TypePlacement;
import de.kimmlingen.dddlens.domain.model.TypeRef;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlacementServiceModuleTest {

    private static final String BASE = "com.example.shop";

    @ParameterizedTest(name = "{0} is module {1}")
    @CsvSource({
        "/repo/.m2/shop-application-1.0.0-SNAPSHOT.jar, shop-application",
        "C:\\repo\\shop-adapter-in-web-2.3.jar, shop-adapter-in-web",
        "classes.jar, classes",
        "/work/order-adapters/target/classes, order-adapters",
        "/work/order-adapters/target/test-classes/, order-adapters",
        "/work/out/enhanced, enhanced",
        "target/classes, classes"
    })
    void shouldNameTheModuleOfAnOrigin(final String origin, final String module) {
        assertThat(PlacementService.moduleName(origin)).isEqualTo(module);
    }

    @Test
    void shouldGiveNoModuleWithoutOrigin() {
        assertThat(PlacementService.moduleName("")).isNull();
        assertThat(PlacementService.moduleName(null)).isNull();
        assertThat(PlacementService.moduleName("/")).isNull();
    }

    @Test
    void shouldDeriveShortAndUniqueAbbreviations() {
        final SortedMap<TypeRef, TypePlacement> placements = new PlacementService(BASE, List.of(), Map.of())
            .placements(origins(
                "domain.Order", "/r/shop-domain-1.0.jar",
                "application.port.in.PlaceOrderUseCase", "/r/shop-application-1.0.jar",
                "adapter.in.web.OrdersController", "/r/shop-adapter-in-web-1.0.jar",
                "adapter.in.what.Other", "/r/shop-adapter-in-what-1.0.jar",
                "adapter.out.jpa.OrderEntity", "/r/shop-apple/target/classes"));

        assertThat(placements.values()).extracting(TypePlacement::module).extracting(ModuleRef::abbreviation)
            .containsExactly("aiw", "aiw2", "app", "app2", "dom");
        assertThat(placements.get(TypeRef.of(BASE + ".domain.Order")))
            .isEqualTo(new TypePlacement(Layer.DOMAIN, new ModuleRef("shop-domain", "dom")));
    }

    @Test
    void shouldUseTheInitialsOfASingleModule() {
        final SortedMap<TypeRef, TypePlacement> placements = new PlacementService(BASE, List.of(), Map.of())
            .placements(origins("domain.Order", "/w/order-adapters/target/classes"));

        assertThat(placements.get(TypeRef.of(BASE + ".domain.Order")).module())
            .isEqualTo(new ModuleRef("order-adapters", "oa"));
    }

    @Test
    void shouldUseConfiguredAbbreviationsFirst() {
        final SortedMap<TypeRef, TypePlacement> placements = new PlacementService(BASE, List.of(),
            Map.of("shop-adapter-in-web", "web", "shop-application", "aiw"))
            .placements(origins(
                "application.X", "/r/shop-application-1.0.jar",
                "adapter.in.web.Y", "/r/shop-adapter-in-web-1.0.jar",
                "adapter.in.what.Z", "/r/shop-adapter-in-what-1.0.jar"));

        assertThat(placements.values()).extracting(TypePlacement::module).extracting(ModuleRef::abbreviation)
            .containsExactly("web", "aiw2", "aiw");
    }

    @Test
    void shouldPlaceTypesWithoutOriginInTheirLayerAndLeaveOutTypesWithoutAnything() {
        final SortedMap<TypeRef, TypePlacement> placements = new PlacementService(BASE, List.of(), Map.of())
            .placements(origins("domain.Order", "", "java.lang.String", ""));

        assertThat(placements).containsOnlyKeys(TypeRef.of(BASE + ".domain.Order"));
        assertThat(placements.get(TypeRef.of(BASE + ".domain.Order"))).isEqualTo(new TypePlacement(Layer.DOMAIN,
            null));
    }

    @Test
    void shouldPlaceDeterministically() {
        final Map<TypeRef, String> first = origins("domain.A", "/r/x-a-1.jar", "domain.B", "/r/x-b-1.jar");
        final Map<TypeRef, String> second = new LinkedHashMap<>();
        new java.util.ArrayList<>(first.entrySet()).reversed().forEach(e -> second.put(e.getKey(), e.getValue()));
        final PlacementService service = new PlacementService(BASE, List.of(), Map.of());

        assertThat(service.placements(second)).isEqualTo(service.placements(first));
    }

    @Test
    void shouldRejectBlankModules() {
        assertThatThrownBy(() -> new ModuleRef("", "x")).isInstanceOf(IllegalArgumentException.class);
    }

    private static Map<TypeRef, String> origins(final String... pairs) {
        final Map<TypeRef, String> origins = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            final String name = pairs[i].startsWith("java.") ? pairs[i] : BASE + "." + pairs[i];
            origins.put(TypeRef.of(name), pairs[i + 1]);
        }
        return origins;
    }
}
