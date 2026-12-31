# Peavine Fine Wine & Spirits
Use Compose for searchable product pages. Next.js serves HTML and forwards assets and API calls to the original Spring Boot application. PostgreSQL stores the catalog. Running Java alone does not serve the new product routes.

## Launch
Install Docker with Compose. From this directory:
1. Copy .env.example to .env. Set DB_PASSWORD to a long random alphanumeric password, and PEAVINE_PUBLIC_ORIGIN to http://localhost:3000 without a trailing slash. Leave integrations disabled until configured.
2. Run docker compose up --build. The Java image runs Maven tests during build. Wait for Spring startup. Check docker compose logs api on failure.
3. Open http://localhost:3000/ then /catalog.html, search Hoegarden, open /products/hoegaarden-belgian-white and add to the pickup list. Check /sitemap.xml, /robots.txt and /api/health. Confirm all three services via docker compose ps.
4. Stop with docker compose down. Keep the database volume. Back up before editing products.

## Verification
With Node 24 run node --test catalog-test.mjs and node web/check.mjs. The latter exercises the route handler with simulated backend responses. It checks homepage body, crawl links, all 343 product pages, canonical tags, structured data, sitemap and 404 behavior. It does not compile Next, run Maven, exercise PostgreSQL or send messages.
Verify the live database with docker compose exec db psql -U peavine -d peavine -c "select count(*) from products"

## Catalog
Spring seeds missing slugs from src/main/resources/static/catalog.json on startup without overwriting existing records. Keep names unique and slugs permanent. Edit the info JSONB field in PostgreSQL, keeping its slug identical to the key. Use visible=false to retire products. Each tier caches up to 30 seconds. No POS, Merchant Center feed, verified prices or stock are included. Cart entries are requests pending staff confirmation. See JAVA-REFERENCE.md for original integration notes only. Configure optional providers and test actual delivery separately.

## Public launch
Review catalog, images, licenses and age restrictions. Pin and review dependencies before deployment. Configure HTTPS and reverse proxy to the web service only, request limits and backups. Set PEAVINE_PUBLIC_ORIGIN to the actual HTTPS origin and recreate containers. Verify canonical links and public access without sign-in. Submit /sitemap.xml in Search Console. Indexing is controlled by Google.

## Phase 0 review

The current release is a reference catalog with optional pickup inquiries. The planned normalized schema and integrations are proposals. No application migration has run.

- [Current architecture, verification results and target design](docs/ARCHITECTURE.md)
- [Database proposal, ER diagram and migration safeguards](docs/DATABASE.md)
- [Local setup, configuration and checks](docs/DEVELOPMENT.md)
- [Deployment and recovery checklist](docs/DEPLOYMENT.md)
- [Phases and decisions awaiting review](docs/ROADMAP.md)
- [Homepage visual baseline](docs/baseline/README.md)
- [Project conventions](AGENTS.md)
