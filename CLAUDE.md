# agate-test-backend

Quarkus test backend of Atlas Agate. Start: **README.md**; details (profiles, Dev Services, environment variables) in **docs/**.

## Renames and Dev Service images

When renaming a profile or bumping a Dev Service image, `git grep` for the old name **and** the old image tag
across the whole repo, including `pom.xml` comments and `docs/`, not only `src/` and the README.

## Stubs of other systems

A test stub of agate-backend answers refusals the way agate-backend does (401/403 as HTTP status, not a 500 or a
SOAP fault), otherwise the client's error translation is never exercised.
