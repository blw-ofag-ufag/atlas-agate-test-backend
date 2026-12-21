# 🌿 Agate Test Backend

Simulates backends that validate Agate tokens. The service exposes the decoded token claims and user-info for the authenticated user, and serves as a reference implementation for
Agate OIDC integration. Through `/api/tvd/users` it calls the SOAP API of `atlas-agate-backend` the way TVD does.

---

## 🚀 Getting Started

You need the JDK pinned in `pom.xml` (`maven.compiler.release`), Docker and AWS SSO access to the Agate dev account, whose ECR holds the Keycloak image
([registry access](docs/local-development.md#registry-access)).

```shell
./mvnw process-resources   # once, on a fresh checkout
./mvnw quarkus:dev
```

Dev mode runs the profile `dev` without any `-Dquarkus.profile`. On a fresh checkout `process-resources` (or
`compile`) must run once first: the WSDL code generation finds its configuration only in `target/classes`.

| What | Where in dev mode |
|---|---|
| Test backend | `http://localhost:8900/test-backend`, Swagger UI at `/test-backend/q/swagger-ui` |
| Keycloak (realm `agate`, Dev Service) | `http://localhost:9999`, shared with `atlas-agate-backend` |
| SOAP API called by `/api/tvd/users` | `atlas-agate-backend` in dev mode, `http://localhost:8901/backend/soap/AdminService/v1_44` |

Tokens come from the Keycloak client `agridata` (users of the realm, password `secret`, scope `openid`). The `.http`
files under `http/` (JetBrains HTTP Client, environment `local`) are ready requests.

## 📚 Documentation

| Topic | |
|---|---|
| [Local development](docs/local-development.md) | Keycloak Dev Service, tokens, the SOAP client, registry access, the realm |
| [Configuration](docs/configuration.md) | Every environment variable of a deployed stage: purpose, mandatory, secret |

---

## 🧪 Tests

`./mvnw verify` runs the tests against the Keycloak Dev Service (random port, ECR access required), Checkstyle and the
build. No test calls agate-backend: the SOAP client runs against a local stub (`SoapStub`).

- `OfferedContractTest` compares the OpenAPI spec this backend offers with `src/test/resources/contract/`. After an
  intended change of the API, rewrite it with `./mvnw test -Dtest=OfferedContractTest -Dcontract.update=true` and
  review its diff in the PR.
- `ModuleArchitectureTest` enforces the module and layer rules (ArchUnit).

## 🔎 Tracing

`quarkus-opentelemetry` continues an inbound W3C `traceparent` header (or starts a new trace) and puts `traceId`/`spanId`
into the MDC; both are part of the log format and the `traceId` is returned in error responses (`ExceptionDto`).
Traces are not exported yet (`quarkus.otel.traces.exporter=none`).

## ⚙️ Build and release

- **Workflow:** the shared [atlas-code-github-workflows](https://github.com/blw-ofag-ufag/atlas-code-github-workflows).
- **Checkstyle:** `./mvnw checkstyle:check`; in the IDE point the Checkstyle plugin at `checkstyle.xml` and exclude
  `*.{sql}`.
- **Versioning:** semantic-release; `package.json` pins the `pnpm` version that runs it, `.releaserc.json` configures
  branches, version strategy and release steps.
- **Banner:** generated with [manytools.org ASCII banner](https://manytools.org/hacker-tools/ascii-banner/), font
  **Slant**.
