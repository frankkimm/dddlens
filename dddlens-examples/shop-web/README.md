# shop-web

Web shop of the customers as an Angular application, only its sources: dddlens reads them, nothing is built or run.
It calls the order service (`order-adapters`) and the payment service (`payment`) of the example system in
`../system`, described by the specifications in `api/`. It shows the patterns the reader of TypeScript knows:

- `HttpClient` with addresses from the environment, fields and a helper method (`OrdersService`)
- a client made by OpenAPI Generator (`generated/orders-api.client.ts`)
- routes loaded on demand (`loadComponent`, `loadChildren`)
- NgRx Store: an action group, an action, an effect as field and a functional effect
- NgRx SignalStore with `withMethods` and `rxMethod` (`PaymentsStore`)
- an own wrapper of HTTP requests (`Gateway.send`), named in the workspace
- a design system whose code is missing (`@acme/design-system`)

`package.json` and `proxy.conf.json` let the wizard of the web UI propose the frontend: the descriptions from the
scripts of `openapi-typescript`, the prefixes from the proxy with the applications on ports 8081 and 8082.
