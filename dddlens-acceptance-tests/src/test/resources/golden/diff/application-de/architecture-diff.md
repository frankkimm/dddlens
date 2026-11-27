## Architektur-Diff: com.example.order

| | von | nach |
|---|---|---|
| Stand | `main` | `feature` |
| dddlens | ${dddlens.version} | ${dddlens.version} |

### Zusammenfassung

| Änderung | Anzahl |
|---|---|
| Rollen geändert | 4 |
| Details geändert | 1 |
| Beziehungen hinzugekommen / entfallen | 2 / 7 |
| Befunde neu / behoben | 2 / 1 |

### Typen

| Typ | Änderung | Vorher | Nachher |
|---|---|---|---|
| `domain.Order` | Details geändert | AGGREGATE_ROOT (identityField: orderId) | AGGREGATE_ROOT |
| `domain.OrderId` | Rolle geändert | IDENTITY | VALUE_OBJECT |
| `domain.OrderLine` | Rolle geändert | ENTITY (identityField: lineId) | VALUE_OBJECT |
| `domain.OrderLineId` | Rolle geändert | IDENTITY | VALUE_OBJECT |
| `domain.PricingPolicy` | Rolle geändert | DOMAIN_SERVICE | – |

### Beziehungen

| Änderung | Von | Nach | Art | Beschriftung |
|---|---|---|---|---|
| entfallen | `application.OrderService` | `domain.PricingPolicy` | USES | pricingPolicy |
| entfallen | `application.OrderSummary` | `domain.Order` | REFERENCES_BY_ID | orderId |
| hinzugekommen | `domain.Order` | `domain.OrderId` | CONTAINS | orderId |
| entfallen | `domain.Order` | `domain.OrderId` | IDENTIFIED_BY | orderId |
| hinzugekommen | `domain.OrderLine` | `domain.OrderLineId` | CONTAINS | lineId |
| entfallen | `domain.OrderLine` | `domain.OrderLineId` | IDENTIFIED_BY | lineId |
| entfallen | `domain.OrderPlaced` | `domain.Order` | REFERENCES_BY_ID | orderId |
| entfallen | `domain.PricingPolicy` | `domain.Money` | PROVIDES | priceOf |
| entfallen | `domain.PricingPolicy` | `domain.Order` | USES | priceOf |

### Befunde

| Änderung | Code | Stufe | Kategorie | Typ |
|---|---|---|---|---|
| neu | DDDLENS-103 | WARNING | UNASSIGNED_IN_SCOPE | `domain.PricingPolicy` |
| neu | DDDLENS-105 | ERROR | MISSING_IDENTITY | `domain.Order` |
| behoben | DDDLENS-117 | INFO | USE_CASE_CHAIN_OPEN | `application.OrderService` |

Verletzte Bedingungen: new-unassigned (1).
