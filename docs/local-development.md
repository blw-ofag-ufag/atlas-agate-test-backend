# Local development

Dev mode (`./mvnw quarkus:dev`, profile `dev`) and the tests (profile `test`) start Keycloak as a Quarkus Dev Service.
The quick start is in the [README](../README.md#-getting-started).

| Dev Service | Dev mode | Tests | Configured in |
|---|---|---|---|
| Keycloak (delivered Agate image) | `localhost:9999`, shared with `atlas-agate-backend` | random port | `quarkus.keycloak.devservices` |

The image is pinned in `application-dev.yml` and `application-test.yml`; keep both in sync with each other and with
`atlas-agate-backend`.

## Keycloak

The **Keycloak Dev Service** runs the delivered Agate Keycloak image from ECR with the realm `agate`, so its custom
mappers are active and tokens look like on the stages. The test backend has the default OIDC tenant only.

- **Shared container.** In dev mode the container listens on 9999 and is shared with `atlas-agate-backend`:
  whichever backend starts first creates it, the other reuses it. Both set `KC_HOSTNAME=http://localhost:9999`
  (`container-env`), so every token carries that issuer, and the same settings for the required action `agis-link`,
  which calls atlas-agate-backend on 8901 (see its `docs/provisioning-and-linking.md`). A new realm takes effect only
  once both backends have been restarted.
- **Tokens.** Local calls get their token from the public client `agridata` (users of the realm, password `secret`);
  it carries the audience `agridata-backend` the test backend checks. Request the scope `openid`: the test backend
  reads the caller's UserInfo, which Keycloak serves only for tokens with it. `/api/tvd/*` needs the role
  `agate.Agate_Testsupport`, which the technical client `agate-playwright` holds (client credentials, secret
  `agate-playwright-secret`).
- **`.http` files.** The JetBrains HTTP Client files under `http/` (environment `local`) run against dev mode. For
  the deployed dev test backend use its Swagger UI
  (`https://backend.blw-agate-dev.pc-core.isceco.admin.ch/test-backend/q/swagger-ui`).
- **Swagger UI login.** *Authorize* lists every grant type Keycloak offers; use the block `authorization_code`
  (client `agridata`, PKCE, scope `openid`). It works on the stages, through eIAM. Locally Keycloak rejects it: the
  local realm lets the client `agridata` redirect to the test frontend only (A1A-608). Use the `.http` files instead.

### Against another Keycloak

Set `QUARKUS_OIDC_AUTH_SERVER_URL` to its realm, e.g. `https://backend.blw-agate-dev.pc-core.isceco.admin.ch/idp/realms/agate`.
The Dev Service then does not start. The SOAP client still asks `localhost:9999` for its token; point it elsewhere
with `ATLAS_SOAP_CLIENT_TOKEN_SERVER_URL` and a client of that Keycloak (`QUARKUS_OIDC_CLIENT_CLIENT_ID`,
`QUARKUS_OIDC_CLIENT_CREDENTIALS_SECRET`).

The Keycloak of [atlas-agate-local](https://github.com/blw-ofag-ufag/atlas-agate-local) also binds 9999 and has the
clients `agridata` and `tvd-agate-api`. Stop it (`docker compose stop keycloak` there) before `quarkus:dev`, or run
against it with `QUARKUS_OIDC_AUTH_SERVER_URL=http://localhost:9999/realms/agate`; its realm is older than the Dev
Service's until A1A-608.

### Registry access

The Keycloak image lives in the private ECR of the Agate dev account (681832766879). Let the
[ECR credential helper](https://github.com/awslabs/amazon-ecr-credential-helper) fetch the token through your AWS
profile whenever Docker or Testcontainers pulls:

1. Docker Desktop for macOS ships `docker-credential-ecr-login`; elsewhere put it on your `PATH`. Check with
   `docker-credential-ecr-login version`.
2. Route the registry to it in `~/.docker/config.json` (Windows: `%USERPROFILE%\.docker\config.json`), keeping the
   existing content:

   ```json
   "credHelpers": {
     "681832766879.dkr.ecr.eu-central-2.amazonaws.com": "ecr-login"
   }
   ```

   Remove a token of an earlier login: `docker logout 681832766879.dkr.ecr.eu-central-2.amazonaws.com`.
3. Make the dev account your default profile; the helper takes it from `AWS_PROFILE`, also when Testcontainers calls
   it from the JVM (`atlas-dev` as set up in
   [pc-core-blw-agate-dev](https://github.com/blw-ofag-ufag/pc-core-blw-agate-dev)):

   ```shell
   echo 'export AWS_PROFILE=atlas-dev' >> ~/.zshrc   # Windows: setx AWS_PROFILE atlas-dev
   ```

   Open a new terminal (and restart your IDE). Use other accounts with an explicit `--profile`.
4. When the SSO session has expired (every 12 h): `aws sso login`.

`no basic auth credentials` means `AWS_PROFILE` is missing in that process or the SSO session has expired; details in
`~/.ecr/log/ecr-login.log`.

Without the helper, log Docker in once per session (on Windows the Credential Manager may reject this token):

```shell
aws sso login --profile atlas-dev
aws ecr get-login-password --region eu-central-2 --profile atlas-dev \
  | docker login --username AWS --password-stdin 681832766879.dkr.ecr.eu-central-2.amazonaws.com
```

CI pulls through its own pull role (`agate-ecr-pull-role`).

### Realm

`src/test/resources/agate-realm.json` is the realm export attached to an
[atlas-agate-keycloak-config](https://github.com/blw-ofag-ufag/atlas-agate-keycloak-config) release (the realm of its
`examples/local`), copied byte-identical into both backends. No hand edits: roles, clients and test users are added
in that module and arrive with its next release. The versioned realm artifact will replace the copy (A1A-602). Bump
the image pin (both profile files) together with the export.

## SOAP client

`/api/tvd/users` calls the SOAP API `AdminService_v1_44` of `atlas-agate-backend` with a client-credentials token.
In dev mode the token comes from the Keycloak Dev Service with the client `tvd-agate-api` and its secret (it holds the
role `agate.Agate_Api_Identitas` the SOAP endpoint requires), and the call goes to agate-backend in dev mode on
port 8901: start it alongside, or point the client elsewhere with `ATLAS_SOAP_CLIENT_ENDPOINT_URL`. The stages fetch
the token over mTLS instead ([configuration](configuration.md)).
