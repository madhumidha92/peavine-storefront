# Peavine Fine Wine & Spirits

The public storefront is Next.js on port 3000. It serves the homepage and browser assets independently and uses Spring Boot and PostgreSQL for the reference catalog. Never publish the Java origin directly. It has no age gate.

## Start locally

**Existing database** — Stop before starting the new API. Follow [upgrade and reconciliation](docs/DATABASE-MIGRATION.md) and [backup and recovery](docs/DATABASE-RECOVERY.md) first.

For a new installation, install Docker with Compose v2 and BuildKit. Copy .env.example to .env if absent, set a new local DB_PASSWORD and set PEAVINE_PUBLIC_ORIGIN to http://localhost:3000 with no trailing slash. Leave live integrations off. Run the following from the repository root.

```sh
docker compose config -q
docker compose up --build -d --wait
curl -fsS http://localhost:3000/api/health/ready
```

Open http://localhost:3000 using that exact hostname. Confirm age, search Hoegarden, open /products/hoegaarden-belgian-white and add it to the pickup list. Try /sitemap.xml and /robots.txt. Stop with docker compose down and retain the database volume.

The age dialog uses a signed, first-party session cookie. Optional persistence defaults to 30 days. Confirmation never replaces physical ID checks. Pickup requires staff confirmation, a valid government-issued photo ID proving age 21+ and payment at the store.

## Catalog
PostgreSQL 17 is required. Flyway installs the storefront schema and imports the 343 reference products only on a new database. A reviewed upgrade imports only the existing Phase 1 rows. Keep the frozen seed and photo manifest unchanged. Use permanent slugs, unique visible names and store listing visibility for retirement. Images and credits follow product UUIDs. Next caches the public catalog for up to 30 seconds. Pickup remains an inquiry without a verified package. There are no seeded offers, POS imports or online payments.

## Staff console

The separate TypeScript console at [/admin](http://localhost:3000/admin) uses Spring Security, [email verification](docs/STAFF-EMAIL.md) or authenticator codes and PostgreSQL-backed sessions. Staff can review the catalog, [edit approved product details and manage store visibility](docs/CATALOG-EDITING.md), and manage access according to their role. The customer storefront does not require an initialized staff account. There is no default account. Configure ADMIN_MFA_KEY and follow [first owner setup](docs/ADMINISTRATION.md) before opening the console.

- [Authentication and recovery](docs/AUTHENTICATION.md)
- [Store authorization matrix](docs/AUTHORIZATION.md)
- [Audit history and retention](docs/AUDIT-LOGGING.md)

## Checks and operating notes

With Docker available for Testcontainers, Java 21 and Node 24 run ./mvnw -B -ntp verify, npm ci --prefix web, npm run build --prefix web, node --test catalog-test.mjs web/foundation.test.mjs and node web/check.mjs. Against a fresh running stack run node web/live-check.mjs. Browser, outage, profile and security instructions are in the guides below. The Java-only guide is historical.

- [Current architecture, verification results and target design](docs/ARCHITECTURE.md)
- [Database schema, ER diagram and migration safeguards](docs/DATABASE.md)
- [Local setup, configuration and checks](docs/DEVELOPMENT.md)
- [Deployment and recovery checklist](docs/DEPLOYMENT.md)
- [Phases and decisions awaiting review](docs/ROADMAP.md)
- [Homepage visual baseline](docs/baseline/README.md)
- [Project conventions](AGENTS.md)
