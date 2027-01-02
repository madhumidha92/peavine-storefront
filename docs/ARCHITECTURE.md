# Storefront architecture

## Staff administration and catalog editing

The Next.js App Router serves a separate strict TypeScript subtree at /admin. Its dynamic HTML contains no private records. Client views request scoped data through the dedicated /admin/api allowlist. The admin proxy streams bounded request input, forwards only the staff session, CSRF and email challenge cookies, CSRF header, verified Origin and a generated correlation ID, and never retries writes. A per-request script nonce, no-store, noindex and framing restrictions apply. The public handler remains independent.

Spring Boot 3.5.16 uses separate public and admin filter chains. The authentication package owns Spring Security configuration, a JPA staff identity and password and factor checks. PostgreSQL holds revocable sessions. Authorization checks active grants. Administration services handle the serialized user changes, owner bootstrap, dashboard and parameterized read-only projections. The [catalog editor](CATALOG-EDITING.md) separates shared copy from store listing writes and serializes them with grant changes. The audit package persists scoped events. The admin identity and session never substitute for customer age checks. See [administration](ADMINISTRATION.md), [authentication](AUTHENTICATION.md), [authorization](AUTHORIZATION.md) and [audit](AUDIT-LOGGING.md).

## Public request path

The sole public service is Next.js App Router on Node 24. [The handler](../web/app/%5B%5B...path%5D%5D/route.js) reads the original HTML and assets directly from the shared static directory. The web image includes them at build time, excluding the product seed and photo manifest. A Spring, PostgreSQL, image or provider outage cannot prevent serving the homepage, age form, logo, hero, styles or local guide. Product content still comes from Spring. Catalog refresh is shared by simultaneous requests, cached for 30 seconds, and fails with 503 after expiration. A valid catalog with an unknown slug returns 404. Neither failure is a stock signal. Next owns the only catalog snapshot.

Only explicitly allowed endpoints reach the private Java 21 service. The customer proxy generates a new correlation ID and passes no raw cookies, customer IP headers or query strings upstream. Reads have two attempts with 3.5-second deadlines and a 150 ms delay. Submissions have one 26-second attempt. JSON inputs have a 12,000-byte cap at both layers. The public submission budget per Next process is 10 requests per signed session and 120 total per fixed minute. Add distributed ingress controls before scaling. Do not expose Spring or assume forwarded headers are trustworthy.

Spring returns safe errors and ECS JSON logs with request IDs and status. All profiles require PostgreSQL 17. Flyway installs the [normalized schema](DATABASE.md) before Hibernate validation. Hikari bounds connection acquisition at 2.5 seconds. Readiness checks the configured active store. Liveness is independent of PostgreSQL. See [migration](DATABASE-MIGRATION.md) and [rollback](DATABASE-RECOVERY.md).

### Catalog module

Inside the Java 21 Spring Boot modular monolith, CatalogController delegates to [ProductCatalog](../src/main/java/com/peavine/site/catalog/service/ProductCatalog.java). Read-only transactions return DTOs from a single Spring Data projection of storefront.catalog_entries. Scalar UUID references avoid lazy traversal. Open Session in View is disabled. Pickup validates all submitted names against one store in a single query, rejecting missing and ambiguous matches. A saved display name can become stale after a rename. A future cart version should carry stable IDs.

Next renders catalog and detail images from the UUID-linked DTO, preserving the legacy photo map for older clients. Canonicals derive from permanent slugs. Optional SEO overrides change titles, descriptions, robots and sitemap eligibility. Neither tier derives a package, price or inventory claim from a label. Product data stays shared, listings belong to stores and price history and balances belong to store and variant pairs.

## Age attestation and discovery

[Age handling](../web/age.mjs) signs an origin-bound first-party HttpOnly SameSite=Lax cookie. A probe detects blocked cookies. A same-origin form POST returns 303 to the original path and query. Confirmation defaults to a browser session with a 24-hour signed upper bound. Remembered confirmation lasts up to 30 days. Denial persists in a session cookie and returns 403 on storefront routes without catalog HTML. Without cookies entry stays blocked. Without JavaScript the form works and inert content remains inaccessible until confirmation. No birth date or identification data is collected. Clearing site data can reset self-attestation. Require valid government-issued photo ID at pickup.

The same HTML, canonical URLs, descriptions and Product JSON-LD are served to all anonymous visitors, with controls inert and product content concealed behind the dialog. There is no user-agent exception. Robots and sitemap remain on their original URLs. The homepage has one LiquorStore object. See [Google policy and deployment limits](DEPLOYMENT.md). No Offer, pricing or stock data is invented.

## Historical Phase 0 review

Reviewed the 100 tracked files at [effd296](https://github.com/madhumidha92/peavine-storefront/tree/effd296). The storefront is useful for finding products and calling the store. It cannot establish that a particular package is available today at a particular price. That distinction governs what Google and customers should see.

### Phase 0 request path

1. Compose publishes Next.js on loopback port 3000. PostgreSQL and Spring are internal. The database has a health check and a named volume. The web service waits for the API container to start, without checking readiness.
2. [The catch-all handler](../web/app/%5B%5B...path%5D%5D/route.js) runs dynamically under Node 24, Next 16 and React 19. [The renderer](../web/render.mjs) uses HTML string replacements against Spring templates. It adds canonical tags, JSON-LD, department links, product detail pages, related products, robots and a sitemap. Other assets and API requests pass through to Spring. The UI is plain HTML, CSS and browser modules. There is no TypeScript component application yet.
3. [Static assets](../src/main/resources/static/) include the landing page, department tiles, occasion prompts, directions, hours, contact form, guide with local answers, tobacco overview, catalog and pickup. Search downloads the entire catalog, normalizes accents, matches token prefixes and aliases, filters departments, sorts and displays 24 more results at a time. “Hoegarden” works through a curated alias. No general fuzzy matching. Photos match exact product names. All 53 mapped files exist. The remaining 290 products have no matched photo.
4. [Spring Boot](../pom.xml) 3.5.16 uses Java 21, Maven, Web MVC, Jackson, embedded Tomcat and the PostgreSQL runtime driver. [ProductCatalog](https://github.com/madhumidha92/peavine-storefront/blob/effd296/src/main/java/com/peavine/site/ProductCatalog.java) runs DDL and seed inserts over direct JDBC. It aggregates all visible rows into memory under a synchronized refresh. Without JDBC_URL it uses bundled JSON. See [database review](DATABASE.md).
5. [SiteApi](../src/main/java/com/peavine/site/SiteApi.java) serves health, settings, contact and chat. [UpstreamClient](../src/main/java/com/peavine/site/UpstreamClient.java) calls Turnstile, Resend, OpenAI Responses and Twilio with Java HttpClient. HTTPS origin checks, action and hostname verification, bounded request bodies, provider timeouts, CSP and redacted settings are useful existing controls. Local defaults disable live submissions and retain the preset guide.
6. [PickupApi](../src/main/java/com/peavine/site/PickupApi.java) validates adult acknowledgment, contact information, UUID, catalog names and quantities. The per-tab sessionStorage list allows 12 distinct items, 12 per line and 24 total. Resend accepts an idempotency key. Staff get a best-effort reference-only SMS. The inbox is the sole operational record. There is no stock reservation or online payment.

### Phase 0 verification

| Check | Observed result |
| --- | --- |
| Maven 3.9.11 package with JDK 21.0.13 | Executable JAR built. 8 Spring MockMvc tests passed, zero skipped. The SMS failure warning is intentional. Providers were replaced with a test subclass. No database in this suite. |
| Node 24.22.3 catalog tests | All 4 passed, including spelling, assortment, filtering and sorting. |
| Node web/check.mjs | Passed all 343 product routes with simulated Spring responses, including crawl links, metadata, missing product and unchanged homepage body. |
| npm install and npm run build | Production build passed with Next 16.5.3 and React and React DOM 19.3.1. Versions can drift without a lockfile. |
| Compose v2.40.3 | Configuration validated using a temporary environment file. The rootless Docker VFS driver exhausted disk unpacking the Maven base image. Full Compose startup remains unverified. |
| Separate production processes and PostgreSQL 17.12 container | JAR and Next server started. SQL confirmed 343 rows and 15 categories. All 360 sitemap entries returned success with expected canonicals. Product pages had pickup controls. Homepage body matched the source. Health and robots worked. Unknown product and disabled tobacco reference returned 404. |
| Browser | See [screenshots and cart check](baseline/README.md). |

A disposable pg_dump and pg_restore recovered 343 distinct slugs. No paid service, public indexing, POS connection, load test or production disaster recovery exercise was attempted. Local success cannot verify Google ranking or merchant eligibility.

### Risks observed before Phase 1

1. **Homepage availability.** Simulating a failed catalog response after cache expiry returned 503 for the homepage, robots, sitemap and catalog routes. The Java health endpoint always returns OK. Serve the homepage independently, validate catalog snapshots, expose dependency readiness and separate liveness. Bound proxy timeouts. Only use stale data for descriptive content. Suppress unverified offers.
2. **Privacy and access.** With JavaScript disabled, a local Chromium submission sent synthetic name, email and message fields in the URL via GET. These can enter history and logs. Use a safe POST fallback or keep submission disabled until ready. The tobacco draft has a feature flag without authentication. Keep it off. Add authorization, centralized errors, rate limits, request-size controls at ingress, log redaction and retention rules before enabling live workflows.
3. **Catalog integrity.** Existing JSONB can omit required fields. A duplicate visible name prevents refresh. The two independent 30-second caches can disagree. Name-based photo and cart links break on renames. Use stable IDs, migrations and database validation. Separate store facts from reference content. The seed contains no populated GTINs, prices or stock.
4. **Fulfillment reliability.** No persistent requests, status history or recovery queue. SMS deduplication lives in one JVM. A restart or second instance can duplicate alerts. Store requests and notification jobs atomically and retry independently.
5. **Discovery.** The homepage emits two LiquorStore objects. Product templates depend on literal HTML and a versioned script path. Product JSON-LD lacks offers or reviews. Avoid adding unsupported claims to qualify for rich results. Missing brand pages, structured breadcrumbs, product social metadata, store selection and eligible inventory feeds limit local discovery.
6. **Release confidence.** No committed npm lockfile, GitHub workflow, environment profiles, dependency scanning or existing database and browser suite. Docker tags float. The root ignore rules omit web build outputs. Pin dependencies, isolate build contexts and gate changes on tests.

## Proposed modular monolith

Keep one Spring application and one PostgreSQL database. Next.js is the browser-facing presentation layer. It calls versioned Spring endpoints. Business rules, authorization and transactional writes belong to Spring. Preserve existing URLs, public API behavior, CSS and cart keys through compatibility adapters.

| Module | Responsibility and boundary |
| --- | --- |
| Catalog and media | Products, brands, categories, variants, immutable slugs and image rights. A storage port uses AWS SDK for Java v2 against local MinIO or production R2. |
| Stores and inventory | Store codes, schedules, verified prices, stock, CSV staging, reconciliation and source timestamps. No assumption of NRS API access. |
| Discovery | Paginated database search, autocomplete, store-aware read models and eligibility checks shared by HTML, JSON-LD and feeds. |
| Pickup and notifications | Order state transitions, durable idempotency, outbox, Resend and Twilio adapters. Keep contact and optional guide separate from checkout. |
| Administration | Spring Security sessions, secure password hashing, role and store permissions, CSRF checks, audit history and restricted operations. |

Use Spring Data JPA for ordinary persistence, targeted SQL for PostgreSQL search and Flyway for schema evolution. Controllers accept validated DTOs. Application services own transactions and call other modules through named interfaces. Keep notification workers in the same deployment initially.

Use Next App Router TypeScript server components for product, brand, category and store pages. Client components handle interactive filters, suggestions and cart controls. Keep the homepage visually identical. Resolve store_code against active stores on the server. Preserve selection through search, cart and pickup. Default to a stable product canonical for equivalent query variants. Use distinct indexable store pages only for meaningful unique local content.

For Hoegaarden, link to the permanent product from the beer department and brand. Show the selected store address and verified package. Emit Product, BreadcrumbList, one consistent LiquorStore identity, page-specific Open Graph and canonical metadata. Add Offer only when the page shows matching current, verified store price and availability. Otherwise show the call-to-confirm fallback. Re-evaluate eligibility at request and feed time, including expiration during cache lifetime. Exclude restricted products and stale offers. Check channel and jurisdiction rules before Merchant Center submission. Verify crawlability, sitemap coverage and structured data in Search Console.

## Approved architecture decisions

- Support multiple stores. Primary store PEAVINE-001 uses America/Los_Angeles. Persist database timestamps in UTC. Use USD and NUMERIC(12,2) money, UUID primary business IDs and string UPC and GTIN values.
- Java 21, Maven and a Spring Boot modular monolith with PostgreSQL 17. Spring Data JPA and Flyway are active. Target Next.js App Router with TypeScript incrementally.
- Use MinIO locally and Cloudflare R2 in production for future images. Start POS integration with NRS CSV import and configurable inventory synchronization.
- Administrative roles will be OWNER, MANAGER and EMPLOYEE. Pickup is pay at store only. No online payment processing. Age self-attestation never replaces physical government-issued ID verification at pickup.
