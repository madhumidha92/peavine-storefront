# Peavine project instructions

## Scope and workflow

- Read README.md and docs/ROADMAP.md before planning a change. Distinguish current behavior from proposals in docs/ARCHITECTURE.md and docs/DATABASE.md. Complete only the authorized phase. Stop after Phase 3A for review before Phase 3B.
- Work on a focused branch. Never push directly to main, deploy to production, or delete existing functionality without approval. Avoid unrelated changes. Keep each phase independently testable and update affected docs and configuration examples.
- Preserve the homepage design, logo, hero image, typography, palette, layout, copy, responsive behavior, accessibility, guide and cart. Require approval before a redesign or intentional baseline change. Compare both screenshots in docs/baseline. Investigate differences before accepting new images.
- Run the checks in docs/DEVELOPMENT.md relevant to the change. Report exact results, omissions and migration impact. Use synthetic fixtures and local fakes. Never call real paid providers in tests.

## Business invariants

- Keep permanent product URLs and existing data. The 343 seed records describe a reference assortment. Never invent UPCs, product facts, prices, availability or integrations. Treat UPCs as strings. Unknown stock differs from zero. Publish offers, feeds and local inventory only with eligible, current, verified store and variant data.
- Support multiple stores. Keep store prices and quantities separate from product identity. Product changes must become database operations requiring no deployment. Start with reviewed NRS exports. Do not assume an API.
- Preserve the per-tab pickup list and quantity limits. Pickup requires confirmation and government-issued photo ID proving age 21+ at collection. No online payment. Keep tobacco in-store only and private draft data off public systems. Respect alcohol policy, source rights and image attribution.

## Engineering conventions

- Target a Java 21 Spring Boot modular monolith and Next.js App Router with strict TypeScript and server rendering. Reuse existing CSS. Use domain-oriented packages, small cohesive functions, explicit names, constructor injection and typed API contracts. Keep controllers thin, transactions in application services and persistence or external clients behind focused interfaces. Avoid speculative frameworks and services.
- Use Maven, Spring Data JPA, Spring Security, PostgreSQL, Flyway and versioned, forward-only migrations. Test upgrades and empty installs. Use exact decimal money, explicit currency and UTC instants. Use PostgreSQL search before adding infrastructure. Keep image metadata in PostgreSQL and binary objects behind AWS SDK v2 storage adapters for MinIO and R2.
- Enforce authorization, validation and rate limits server-side. Deny privileged operations by default. Keep credentials external and customer information out of logs, URLs and test artifacts. Document environment variable names with empty examples. Use least privilege, explicit timeouts, idempotent retries and audited writes.

## Approved architecture decisions

- Support multiple stores. Primary store PEAVINE-001 uses America/Los_Angeles. Persist database timestamps in UTC. Use USD and NUMERIC(12,2) money, UUID primary business IDs and string UPC and GTIN values.
- Java 21, Maven and a Spring Boot modular monolith with PostgreSQL 17. Use Spring Data JPA and Flyway. Target Next.js App Router with TypeScript incrementally.
- Use MinIO locally and Cloudflare R2 in production for future images. Start POS integration with NRS CSV import and configurable inventory synchronization.
- Administrative roles will be OWNER, MANAGER and EMPLOYEE. Pickup is pay at store only. No online payment processing. Age self-attestation never replaces physical government-issued ID verification at pickup.


## Phase 1 safeguards

- Expose only Next.js. Serve homepage assets locally, preserve anonymous server-rendered metadata and gate all new customer pages. Never bypass self-attestation based on User-Agent. Require a signed decision and validate the configured origin on writes.
- Keep forms POST-only and safe without scripts. Never log bodies, URLs, authorization headers, cookies, phone numbers or customer contact details. Do not trust forwarded IP headers directly. Never retry a customer submission automatically.
- Keep the npm lockfile, checksum-verified Maven wrapper, digest-pinned images and SHA-pinned actions current. Run node web/live-check.mjs only against an isolated fresh seed. Keep original and age-gate baselines separate. A portable CI check does not substitute for the reference pixel comparison.

## Phase 2 persistence

- Read docs/DATABASE.md, docs/DATABASE-MIGRATION.md and docs/DATABASE-RECOVERY.md before changing persistence. Keep storefront migrations forward-only. Never change V3 inputs, seed at runtime, bypass validation or baseline an unknown database.
- Use PostgreSQL 17 Testcontainers and JUnit 5. Test both new and restored databases. Keep fixture products, balances, prices and stores isolated. Retain the Phase 1 snapshot until explicit sign-off.
- Keep Hibernate in validate mode and Open Session in View disabled. Use transactional services, typed DTOs, bounded queries and UUID associations. Preserve public slugs on rename. Do not equate a reference listing with a verified package.

## Staff security

- Read docs/ADMINISTRATION.md, docs/AUTHENTICATION.md, docs/AUTHORIZATION.md and docs/AUDIT-LOGGING.md before changing admin code. Preserve V1–V5. Keep the public frontend independent from the TypeScript /admin subtree.
- Never place credentials or setup material in URLs, logs, browser storage, test reports or screenshots. Use explicit CLI owner initialization only. Test with newly generated synthetic credentials on isolated databases.
- Keep server-side session checks, MFA, Origin and CSRF enforcement, scope checks, last-owner serialization, redacted audit and credential revocation together. Exercise the full browser flow and concurrent owner tests before changing permissions.
