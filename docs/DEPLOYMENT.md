# Deployment and recovery checklist

Phase 3A requires separate approval before any deployment. Use the [migration checklist](DATABASE-MIGRATION.md) and [recovery runbook](DATABASE-RECOVERY.md). Freeze old writes and retain a verified copy before upgrading. PostgreSQL 17 and btree_gist are required. Compose uses a single database identity locally. Separate Flyway credentials from restricted runtime access before production. Compose is the local reference. The Java-only instructions in JAVA-REFERENCE.md omit Next routes. Run the full Compose job on a runner with adequate storage before releasing. See [configuration](DEVELOPMENT.md).

## Staff release safeguards

Before any rollout, rehearse V5 and V6 and the [staff procedures](ADMINISTRATION.md) on an isolated restore. Set a unique, separately escrowed ADMIN_MFA_KEY through a managed secret store. Ensure no proxy or CDN caches /admin or records credential fields, cookies or CSRF tokens. Preserve Origin and multiple Set-Cookie headers. Use HTTPS and the public origin consistently. Require two enrolled owners, least-privilege database accounts, edge throttling, audit retention approval and restore drills before opening administrative traffic. See [authentication](AUTHENTICATION.md) and [audit](AUDIT-LOGGING.md).

## Operations and recovery

- Set APP_ENV and SPRING_PROFILES_ACTIVE to production together. Set PEAVINE_PUBLIC_ORIGIN to the exact HTTPS origin, AGE_COOKIE_SECRET to a stable external random value shared by all web replicas and DB_PASSWORD via secret injection. Rotate the signing key to invalidate decisions. Do not reuse local keys. Validate a fresh session and cookie attributes after restart.
- Keep the public host behind TLS. Disable request body, query and cookie logging. Overwrite forwarded IP headers at the last trusted proxy and rate-limit by the authenticated network peer there. Next ignores client-supplied IPs and caps per-session and aggregate submissions in each process. Spring trusts no forwarded headers. Same-origin checks and JSON-only customer writes protect current endpoints. Reassess CSRF and session protections for future authenticated administration.
- GET /health/live checks Next. GET /api/health/live checks Spring through Next. GET /api/health and /api/health/ready include active store and PostgreSQL connectivity. Expect 503 on failed dependencies, without exception details. Observe X-Request-ID and correlate with ECS Java logs. Do not restart a healthy web service for database readiness failures.
- During an outage, confirm the homepage, phone fallback and local guide. Check docker compose ps, database health, network, disk, credentials and visible product fields. Restore connectivity or correct invalid data. A warm descriptive cache can answer until expiry. Then product routes and sitemap return 503. Missing products return 404 after successful refresh. Recheck readiness, the sitemap and a known product after recovery. Allow for pool reconnection and a Next cache of up to 30 seconds. Do not substitute seed inventory.
- Diagnose builds with df -h, docker info, docker system df, docker compose config -q and docker compose build --check. Inspect context size with docker compose --progress plain build. VFS can copy every layer and exhaust small workspaces. Use a larger isolated runner or a supported copy-on-write driver. Never prune unrelated volumes or images. Phase 1 local VFS verification was stopped for disk pressure. GitHub Actions provides the independent full build and startup check.
- Stop services with docker compose down. Both application services have a 35-second stop window. Spring uses graceful shutdown and Node runs directly as PID 1. Keep the PostgreSQL volume and rehearse recovery.

## Google eligibility boundaries

[Google Search Central](https://developers.google.com/search/docs/appearance/avoid-intrusive-interstitials) distinguishes mandatory interstitials and recommends verified Googlebot access without an age prompt. [Merchant Center landing page requirements](https://support.google.com/merchants/answer/4752265) accommodate legally required age checks and still require compliant product landing pages after entry. Neither source establishes that this store qualifies for an exception.

The current implementation keeps original URLs, metadata, server-rendered product content, canonical links and sitemaps. It serves the same gated document to crawlers and visitors. A crawler may not interact with the gate. There is no verified crawler exception, user-agent override or eligibility guarantee. Before launch review the legal basis, verified crawler handling, alcohol channel and location rules, and test rendered pages using Search Console and Merchant Center diagnostics. Verified price, availability, order eligibility and feeds remain future work. Self-attestation cannot replace an in-person ID check.

## Before public access

- Build reviewed artifacts once, pin image versions and digests, use a lockfile and npm ci, scan dependencies and images, and test staging with a restored database. Keep a known-good release and compatibility plan. Define separate local, test and production profiles. Production should fail closed on missing database configuration.
- Terminate HTTPS at a trusted proxy. Route only to web, keep API and database private, and restrict forwarded headers. Set the public HTTPS origin consistently. Verify canonical hosts, redirects, CSP, HSTS after TLS validation, request limits, timeouts, rate limits, same-origin policy and safe error responses.
- Use a secret manager and least-privilege runtime identities. Separate schema migration rights from application rights. Disable tobacco drafts. Protect admin sessions with secure HttpOnly cookies, CSRF controls, limited lifetimes and role checks. Keep customer text and credentials out of telemetry. Set retention and deletion policies.
- Monitor web and API error rates, response time, database readiness, catalog age, import failures, backup age and notification backlog. Add correlation IDs and alert ownership. Use the liveness and readiness paths below.
- Keep providers disabled until approved. Use fakes in automated tests. Separately authorize any real inbox, sender, Turnstile, AI or SMS verification. Review privacy notices, staff confirmation procedures, ID checks, alcohol promotion restrictions, tobacco content, photo licenses and feed eligibility.
- Verify the homepage screenshots, store hours and phone, crawl paths, search and pickup in staging. Confirm inaccurate or stale data cannot produce an Offer or feed entry. Verify Merchant Center eligibility before enabling exports. Indexing and ranking remain Google's decision.

## Backup and restore

The named volume persists across restarts. It does not protect against host loss or bad edits. Schedule encrypted off-host backups, restrict access, monitor completion and test restores regularly. Agree on retention, acceptable data loss and recovery time. Add continuous WAL archiving when recovery objectives require it. Include private originals, object metadata, image rights, configuration and release identifiers as storage evolves.

For a **local rehearsal** with the current Compose database, run from the checkout using a new protected path outside the repository. Use a fresh target database for each restore.

```sh
umask 077
backup_dir=$(mktemp -d)
docker compose exec -T db pg_dump -U peavine -d peavine -Fc > "$backup_dir/catalog.dump"
docker compose exec -T db pg_restore --list < "$backup_dir/catalog.dump"
docker compose exec -T db createdb -U peavine peavine_restore
docker compose exec -T db pg_restore -U peavine --exit-on-error --no-owner -d peavine_restore < "$backup_dir/catalog.dump"
docker compose exec -T db psql -U peavine -d peavine_restore -c "select count(*), count(distinct slug) from storefront.products"
```

Check every exit code. Compare with source counts, visibility, sample edits and expected slugs. Phase 0 verified a dump and isolated restore on PostgreSQL 17.12 with 343 distinct seed slugs. For a real incident, stop writes and notifications, preserve the affected state, restore in an isolated environment, validate schema, records and images, and reconcile changes since the backup. Test the matching application version with external delivery disabled. Obtain operational sign-off before switching traffic. Monitor errors, avoid replaying delivered requests and record actual recovery time.
