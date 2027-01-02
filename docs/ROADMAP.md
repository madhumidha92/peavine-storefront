# Incremental delivery plan

The first business milestone is a searchable permanent page with verifiable North Reno product information. A customer should be able to find Hoegaarden, identify the right package and store, and see trustworthy information or a clear invitation to call. No Google placement is guaranteed.

| Phase | Deliverable | Exit evidence |
| --- | --- | --- |
| 0 · Review | Document current behavior, proposal, risks, recovery and screenshots. | [Results](ARCHITECTURE.md) and [baseline](baseline/README.md) reviewed. Approved. |
| 1 · Reliability and age gate | Pin dependencies and Docker inputs, add ignore rules, profiles and GitHub Actions. Fix contact GET fallback, isolate homepage from catalog refresh, add readiness, proxy deadlines, safe errors, rate limits and signed 21+ self-attestation. | Clean Compose boot, catalog outage test, no personal data in URLs, unchanged homepage and cart. Approved. |
| 2 · Data | Installed [15 normalized tables](DATABASE.md), Flyway, JPA and PostgreSQL Testcontainers. Preserved store listings, UUID-linked images and inquiry reads. | Empty and legacy databases pass migration tests. No lost edits, hidden rows or links. Unknown offers remain absent. Approved. |
| 3A · Administrative foundation | [Staff console](ADMINISTRATION.md), protected sessions, TOTP, store-scoped grants, staff management, audit history and read-only catalog. | Test authentication, recovery, cross-store denial, last-owner concurrency and customer regressions. Phase 3B implementation authorized on a separate branch. Review and local Mac testing remain open. |
| 3B · Catalog editing | [Edit shared product copy and search metadata, hide and publish existing store listings](CATALOG-EDITING.md). | Permission matrix, CSRF, validation and audit tests. An authorized change appears without redeployment. |
| 4 · NRS CSV | Implement preview, mapping, dry runs, warnings, transactional apply, history and reconciliation. | Replaying the same file has no duplicate effect. Bad rows cannot partially publish. Staff approve a redacted representative export. |
| 5 · Search and pages | Move rendering incrementally to TypeScript App Router. Add paginated search, filters, sort, autocomplete, store_code, brand and category pages, structured breadcrumbs, social metadata and deduplicated store data. | Correct package and store from spelling variants, no full-catalog browser download, unchanged URLs, sitemap and visual checks. |
| 6 · Images | Add local MinIO, R2 adapter, upload controls, licensing and rendition pipeline. | Verified media migration, private originals, valid public images, attribution and invalid upload tests. |
| 7 · Pickup | Preserve existing cart and introduce transactional orders, history, staff actions, retries and provider adapters. | Test every state transition, duplicate submissions, timeouts, restart and notification failure. No payments. |
| 8 · Local discovery and launch | Generate eligible store offers and feeds, validate freshness, rehearse recovery and complete operational and policy review. | Compare page, structured data, CSV source and feed for the same store and package. Prove stale, unknown and prohibited items are excluded. Obtain launch approval separately. |

## Implementation boundaries

- NRS starts with a CSV import interface. Preserve UPC strings, normalize units and match exact variants. Flag conflicting duplicates and unmatched rows for staff. Record source time, mapping version and digest. Preview changes by store, separate full snapshots from deltas, reject stale imports and never infer zero from an absent row without an agreed rule. Apply validated writes atomically with a reconciliation report. Add an API adapter only if NRS confirms one.
- Images require authenticated uploads, byte and pixel limits, MIME and decoded format validation, SHA-256 duplicate checks, metadata stripping and license review. Generate WebP within 200, 600 and 1600 pixel square bounds, preserving aspect ratio without upscaling. Use a configurable CDN host with explicit CSP permissions. Order images and designate one primary. Track failures and clean orphaned objects safely.
- CI runs JUnit 5, MockMvc, PostgreSQL Testcontainers, Flyway, search fixtures, frontend checks and Playwright. Include mobile and desktop visual checks, accessible navigation, pickup failure paths, dependency scanning and a Compose smoke run. Keep network providers fake.
- Keep future pull requests small. Each phase must preserve prior checks, document upgrade and rollback behavior, and ship disabled if a new workflow lacks approval.

## Open decisions for subsequent phases

1. Confirm the holiday hours owner for PEAVINE-001 and future stores.
2. Obtain a redacted NRS export and data dictionary. Confirm package units, UPC exceptions, inventory semantics, promotions, update frequency, verification owner and expiration thresholds.
3. Decide how anonymous reference inquiries map to verified variants and how long to retain pickup details. Confirm role permissions, identity provider, notification escalation and audit retention.
4. Approve image rights, private storage and CDN domains, production host, backup targets and monitoring responsibility.
5. Confirm the canonical domain, Search Console ownership, permitted alcohol listings, feed destinations and store-specific landing page strategy. Keep restricted listings out until reviewed.
