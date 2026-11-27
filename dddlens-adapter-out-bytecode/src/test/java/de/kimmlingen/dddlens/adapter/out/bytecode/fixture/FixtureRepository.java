package de.kimmlingen.dddlens.adapter.out.bytecode.fixture;

import java.util.function.Function;

/**
 * Test fixture: a parameterized interface, used to check type arguments of supertypes.
 */
public interface FixtureRepository extends Function<FixtureOrderId, FixtureOrder> {
}
