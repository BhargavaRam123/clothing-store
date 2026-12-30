# Phase 1: foundation

**One application, split into modules.** Each business area will be a package under `com.clothingstore`. `ModularityTest` fails the build if one module reaches into another's internals or if modules depend on each other in a circle.

**Tests use real PostgreSQL.** In-memory databases behave differently for locking and SQL features, and locking is what will stop us overselling. Testcontainers starts a throwaway Postgres in Docker. Names ending in `Test` are fast; names ending in `IT` need Docker.

**Flyway owns the schema.** Every database change is a numbered SQL file in Git. Hibernate only validates, so it can never alter production tables.

**Missing settings stop the app.** Database settings have no defaults outside the `local` profile, so a badly configured deployment fails at startup instead of when a customer arrives.

**Two kinds of health check.** Liveness asks "should this process be restarted?". Readiness asks "can it serve customers?" and includes the database. A database outage should stop traffic, not cause a restart loop.

**Little is exposed.** Only health is public, without internal details. API docs are off outside local development.

**The browser sees one address.** The Angular dev server forwards `/api` to Spring Boot, as CloudFront will in production. That avoids CORS and lets login use secure same-site cookies in phase 2.

**The supply chain is pinned.** GitHub Actions are pinned to commits, npm to its lock file, and Dependabot proposes updates that must pass the same checks.
