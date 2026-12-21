# Configuration (environment variables)

The repository holds only what applies everywhere (`application.yml`) or to dev mode and tests (`application-dev.yml`,
`application-test.yml`). A deployed stage runs the built-in profile `prod`, which has no file of its own. Everything
a stage needs comes from these environment variables, set in `terraform/agate-test-backend.tf` of
`pc-core-blw-agate-<stage>`.

A variable overrides the property of the same name (upper case, every other character `_`), e.g.
`QUARKUS_TLS_MTLS_KEY_STORE_P12_PATH` for `quarkus.tls.mtls.key-store.p12.path`. Values fixed at build time cannot be
changed by a variable; they are set in `application.yml` (e.g. `quarkus.swagger-ui.oauth-client-id`).

## Set by hand: required

Without any of the first five the application does not start; the error names the variable or the property it maps to.
Without the keystore itself, the start fails on the missing file at the keystore path.

| Variable | Purpose | Mandatory | Secret |
|---|---|---|---|
| `QUARKUS_OIDC_AUTH_SERVER_URL` | Realm the test backend validates tokens against, e.g. `https://<backend-host>/idp/realms/agate` | yes | no |
| `SOAP_ENDPOINT_URL` | SOAP endpoint of agate-backend, `http://agate-backend:8901/backend/soap/AdminService/v1_44` over Service Connect | yes | no |
| `OIDC_CLIENT_AUTH_SERVER_URL` | Realm the SOAP client gets its token from, through the mTLS listener: `https://<backend-host>:8443/idp/realms/agate` | yes | no |
| `QUARKUS_TLS_MTLS_KEY_STORE_P12_PATH` | Path of the PKCS12 keystore of that mTLS call, `/deployments/certs/agate-client.p12` | yes | no |
| `QUARKUS_TLS_MTLS_KEY_STORE_P12_PASSWORD` | Its password | yes | yes |
| `MTLS_CLIENT_KEYSTORE_P12_BASE64` | The keystore, base64; the `Dockerfile` entrypoint writes it to the path above | yes | yes |

## Set by hand: optional

Without them the default of `application.yml` applies, which is the safe one for production.

| Variable | Purpose | Default | Secret |
|---|---|---|---|
| `QUARKUS_HTTP_CORS_ORIGINS` | Origins of the frontends allowed to call the API | none: browsers on other origins are refused | no |
| `QUARKUS_SWAGGER_UI_ENABLED` | `true` serves the Swagger UI (the OpenAPI document is always served) | `false` | no |
| `ATLAS_EXCEPTION_HANDLING_RETURN_DEBUG` | `true` adds debug details to error responses; never on prod | `false` | no |
| `TZ` | Time zone of the container, `Europe/Zurich` | UTC | no |

## Provided, but not read

The blueprint also injects variables the test backend does not use: `AWS_REGION` and `OTEL_*` (every container),
`SERVICE_CONNECT_UPSTREAMS` (Service Connect members).
