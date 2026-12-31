# Deployment and recovery checklist

Phase 0 made no deployment. Compose is the local reference. The Java-only instructions in JAVA-REFERENCE.md omit Next routes. A clean Compose build on a runner with adequate storage is still a release gate. See [configuration](DEVELOPMENT.md).

## Before public access

- Build reviewed artifacts once, pin image versions and digests, use a lockfile and npm ci, scan dependencies and images, and test staging with a restored database. Keep a known-good release and compatibility plan. Define separate local, test and production profiles. Production should fail closed on missing database configuration.
- Terminate HTTPS at a trusted proxy. Route only to web, keep API and database private, and restrict forwarded headers. Set the public HTTPS origin consistently. Verify canonical hosts, redirects, CSP, HSTS after TLS validation, request limits, timeouts, rate limits, same-origin policy and safe error responses.
- Use a secret manager and least-privilege runtime identities. Separate schema migration rights from application rights. Disable tobacco drafts. Protect admin sessions with secure HttpOnly cookies, CSRF controls, limited lifetimes and role checks. Keep customer text and credentials out of telemetry. Set retention and deletion policies.
- Monitor web and API error rates, response time, database readiness, catalog age, import failures, backup age and notification backlog. Add correlation IDs and alert ownership. Current /api/health indicates process availability only.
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
docker compose exec -T db psql -U peavine -d peavine_restore -c "select count(*), count(distinct slug) from products"
```

Check every exit code. Compare with source counts, visibility, sample edits and expected slugs. Phase 0 verified a dump and isolated restore on PostgreSQL 17.12 with 343 distinct seed slugs. For a real incident, stop writes and notifications, preserve the affected state, restore in an isolated environment, validate schema, records and images, and reconcile changes since the backup. Test the matching application version with external delivery disabled. Obtain operational sign-off before switching traffic. Monitor errors, avoid replaying delivered requests and record actual recovery time.
