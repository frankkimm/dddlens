# Architecture diff: workspace dddlens-workspace

`FROM` → `TO`

| Application | Result |
|---|---|
| order-adapters | 2 changes |
| payment | no change |

## System

### Connections

| Change | From | To | Interface | Client |
|---|---|---|---|---|
| added | order-adapters | payment | `com.example.payment.api.rest.PaymentApi` | `com.example.shop.adapter.out.payment.PaymentRestClient` |

### Relationships

| Downstream | Upstream | Before | After |
|---|---|---|---|
| order-adapters | payment | – | anticorruption-layer (suggested) |

## order-adapters

### Summary

| Change | Count |
|---|---|
| Used interfaces added / removed | 1 / 0 |
| Operations added / removed | 1 / 0 |

### Edges of the application

| Change | Kind | Element | Belongs to |
|---|---|---|---|
| added | used interface | `adapter.out.payment.PaymentRestClient` | – |
| added | operation | `pay (POST /payments)` | `adapter.out.payment.PaymentRestClient` |

Failed conditions: new-system-relation (1).
