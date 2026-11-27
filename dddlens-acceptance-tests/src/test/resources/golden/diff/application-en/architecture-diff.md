## Architecture diff: com.example.order

| | from | to |
|---|---|---|
| State | `main` | `feature` |
| dddlens | ${dddlens.version} | ${dddlens.version} |

### Summary

| Change | Count |
|---|---|
| Roles changed | 4 |
| Details changed | 1 |
| Relations added / removed | 2 / 7 |
| Findings new / resolved | 2 / 1 |

### Types

| Type | Change | Before | After |
|---|---|---|---|
| `domain.Order` | details changed | AGGREGATE_ROOT (identityField: orderId) | AGGREGATE_ROOT |
| `domain.OrderId` | role changed | IDENTITY | VALUE_OBJECT |
| `domain.OrderLine` | role changed | ENTITY (identityField: lineId) | VALUE_OBJECT |
| `domain.OrderLineId` | role changed | IDENTITY | VALUE_OBJECT |
| `domain.PricingPolicy` | role changed | DOMAIN_SERVICE | – |

### Relations

| Change | From | To | Kind | Label |
|---|---|---|---|---|
| removed | `application.OrderService` | `domain.PricingPolicy` | USES | pricingPolicy |
| removed | `application.OrderSummary` | `domain.Order` | REFERENCES_BY_ID | orderId |
| added | `domain.Order` | `domain.OrderId` | CONTAINS | orderId |
| removed | `domain.Order` | `domain.OrderId` | IDENTIFIED_BY | orderId |
| added | `domain.OrderLine` | `domain.OrderLineId` | CONTAINS | lineId |
| removed | `domain.OrderLine` | `domain.OrderLineId` | IDENTIFIED_BY | lineId |
| removed | `domain.OrderPlaced` | `domain.Order` | REFERENCES_BY_ID | orderId |
| removed | `domain.PricingPolicy` | `domain.Money` | PROVIDES | priceOf |
| removed | `domain.PricingPolicy` | `domain.Order` | USES | priceOf |

### Findings

| Change | Code | Severity | Category | Type |
|---|---|---|---|---|
| new | DDDLENS-103 | WARNING | UNASSIGNED_IN_SCOPE | `domain.PricingPolicy` |
| new | DDDLENS-105 | ERROR | MISSING_IDENTITY | `domain.Order` |
| resolved | DDDLENS-117 | INFO | USE_CASE_CHAIN_OPEN | `application.OrderService` |

Failed conditions: new-unassigned (1).
