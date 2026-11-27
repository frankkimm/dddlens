# Assignment report

## Summary

| DDD role / Hexagonal role | Count |
|---|---:|
| AGGREGATE_ROOT | 1 |
| ENTITY | 1 |
| IDENTITY | 2 |
| APPLICATION_SERVICE | 1 |
| PRIMARY_PORT | 1 |
| ERROR | 0 |
| WARNING | 4 |
| INFO | 0 |

## Types and roles

| Type | DDD role | Hexagonal role | Source | Overruled |
|---|---|---|---|---|
| `com.example.order.application.PlaceOrderUseCase` | APPLICATION_SERVICE | PRIMARY_PORT | YAML_CLASS classes[application.PlaceOrderUseCase]; YAML_CLASS classes[application.PlaceOrderUseCase] |  |
| `com.example.order.domain.Order` | AGGREGATE_ROOT |  | JMOLECULES AggregateRoot |  |
| `com.example.order.domain.OrderId` | IDENTITY |  | JMOLECULES Identifier |  |
| `com.example.order.domain.OrderLine` | ENTITY |  | CODE_MARKER_DLC Entity | VALUE_OBJECT (YAML_CLASS classes[domain.OrderLine]) |
| `com.example.order.domain.OrderLineId` | IDENTITY |  | CODE_MARKER_DLC Identity |  |

## Findings

| Severity | Category | Message |
|---|---|---|
| WARNING | CONFLICT_CODE_YAML | DDDLENS-101 com.example.order.domain.OrderLine: role ENTITY from CODE_MARKER_DLC Entity overrules role VALUE_OBJECT from YAML_CLASS classes[domain.OrderLine]. |
| WARNING | UNASSIGNED_IN_SCOPE | DDDLENS-103 com.example.order.application.PlaceOrderHandler has no role. |
| WARNING | UNASSIGNED_IN_SCOPE | DDDLENS-103 com.example.order.domain.Coupon has no role. |
| WARNING | ORPHAN_CONFIG_ENTRY | DDDLENS-104 classes[domain.Missing] matches no type. |
