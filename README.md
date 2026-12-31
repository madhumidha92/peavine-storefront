# Peavine Fine Wine & Spirits

The public storefront is Next.js on port 3000. It serves the homepage and browser assets independently and uses Spring Boot and PostgreSQL for the reference catalog. Never publish the Java origin directly. It has no age gate.

## Start locally

Install Docker with Compose v2 and BuildKit. Copy .env.example to .env if absent, set a new local DB_PASSWORD and set PEAVINE_PUBLIC_ORIGIN to http://localhost:3000 with no trailing slash. Leave live integrations off. Run the following from the repository root.

```sh
docker compose config -q
docker compose up --build -d --wait
curl -fsS http://localhost:3000/api/health/ready
```

Open http://localhost:3000 using that exact hostname. Confirm age, search Hoegarden, open /products/hoegaarden-belgian-white and add it to the pickup list. Try /sitemap.xml and /robots.txt. Stop with docker compose down and retain the database volume.

The age dialog uses a signed, first-party session cookie. Optional persistence defaults to 30 days. Confirmation never replaces physical ID checks. Pickup requires staff confirmation, a valid government-issued photo ID proving age 21+ and payment at the store.

## Catalog
Spring seeds missing slugs from src/main/resources/static/catalog.json on startup without overwriting existing records. Keep names unique and slugs permanent. Edit the info JSONB field in PostgreSQL, keeping its slug identical to the key. Use visible=false to retire products. Each tier caches up to 30 seconds. No POS, Merchant Center feed, verified prices or stock are included. Cart entries are requests pending staff confirmation. See JAVA-REFERENCE.md for original integration notes only. Configure optional providers and test actual delivery separately.

## Checks and operating notes

With Java 21 and Node 24 run ./mvnw -B -ntp verify, npm ci --prefix web, npm run build --prefix web, node --test catalog-test.mjs web/foundation.test.mjs and node web/check.mjs. Against a fresh running stack run node web/live-check.mjs. Browser, outage, profile and security instructions are in the guides below. The Java-only guide is historical.

- [Current architecture, verification results and target design](docs/ARCHITECTURE.md)
- [Database proposal, ER diagram and migration safeguards](docs/DATABASE.md)
- [Local setup, configuration and checks](docs/DEVELOPMENT.md)
- [Deployment and recovery checklist](docs/DEPLOYMENT.md)
- [Phases and decisions awaiting review](docs/ROADMAP.md)
- [Homepage visual baseline](docs/baseline/README.md)
- [Project conventions](AGENTS.md)
