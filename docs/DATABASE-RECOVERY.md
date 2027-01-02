# Backup, restore and rollback

Use a disposable local project for rehearsals. Production changes require separate authorization. Preserve the original volume. Never point two versions of the application at a shared writable database. Do not commit backups, logs, credentials or customer records.

## Local logical backup

Stop catalog writes and background integrations. Record the source host, database, release commit, PostgreSQL version, Flyway history if present and the [verification counts](DATABASE-MIGRATION.md). Back up the entire database including public, storefront and Flyway history. Preserve the matching image files, manifests, build and role configuration separately. This example uses the Compose service, a new private directory and a fresh target name.

```sh
set -eu
umask 077
backup_dir=$(mktemp -d)
docker compose exec -T db pg_dump -U peavine -d peavine -Fc > "$backup_dir/catalog.dump"
sha256sum "$backup_dir/catalog.dump" > "$backup_dir/catalog.sha256"
sha256sum -c "$backup_dir/catalog.sha256"
docker compose exec -T db pg_restore --list < "$backup_dir/catalog.dump"
docker compose exec -T db createdb -U peavine -T template0 peavine_rehearsal
docker compose exec -T db pg_restore -U peavine -d peavine_rehearsal \
  --no-owner --exit-on-error --single-transaction < "$backup_dir/catalog.dump"
docker compose exec db psql -U peavine -d peavine_rehearsal
```

Use a different unused name for each attempt. Compose targets peavine by default. Restoring peavine_rehearsal does not switch the application. Use a distinct isolated stack or explicitly configure an isolated JDBC connection for application checks. Check extension availability and reapply least-privilege grants for the target roles. Never expose PostgreSQL publicly.

For Phase 1 compare both source and restore before upgrade.

```sql
select count(*),count(distinct slug),count(*) filter(where visible),
       md5(string_agg(jsonb_build_array(slug,info,visible)::text,',' order by slug))
from public.products;
```

The checksum here only detects differences between two local query results. Verify the archive separately using SHA-256. For Phase 2 compare schema history, counts, hidden flags, edited fields, associations, prices and current balances with the snapshot. Inspect local image bytes against stored SHA-256. Start the matching release with delivery disabled and check readiness, catalog, routes, cart and age gate. Run migration tests on a separate copy before changing releases.

## Rollback decisions

1. If validation fails before traffic moves, leave the original stack serving. Quarantine the failed candidate, collect redacted diagnostics, correct the migration through review and rehearse again on a clean restore.
2. If traffic has moved, freeze edits and notification processing. Dump the affected state first. Identify all accepted changes since cutover and reconcile them before reverting. The old public.products snapshot does not track new writes. Avoid replaying customer messages.
3. Prefer a forward fix for new data. If rollback is necessary, restore the last verified complete backup in isolation, pair it with the matching release and verify before redirecting traffic. Phase 1 startup can reinsert deleted seed slugs. Compare against the frozen source and block cutback if it would reintroduce retired data. Never erase migration history to downgrade.
4. Obtain operational sign-off, switch routing once, observe health and errors, and retain the incident copies until review. Record actual recovery time and data loss. Require encrypted off-host backups, periodic restore exercises and agreed retention, recovery point and recovery time targets before launch. Add WAL archiving if point-in-time recovery is needed.

The Phase 2 local PostgreSQL 17.12 rehearsal restored 343 matching Phase 1 records. Testcontainers also performed pg_dump and pg_restore of an edited 344-row fixture before upgrade. Neither rehearsal used a production system.

## Phase 3A staff recovery

Keep independent escrow of the MFA encryption key for each backup generation. Restore in an isolated environment with matching key material, compare grants and active owners with the incident record and verify that immutable audit history survived. Before routing traffic, invalidate all restored sessions. A privileged operator may execute `DELETE FROM storefront.admin_sessions` on the isolated restored database to sign everyone out. Reconcile any password resets, disabled accounts, consumed recovery codes, TOTP changes and grant revocations since the backup. Require re-enrollment when recovery data could have been replayed. For V6 and later, discard restored email challenges as well as sessions before enabling sign-in. Reconcile verification method changes. Do not replay bootstrap or discard the audit table. The Phase 2 application lacks these security features. Keep admin routes closed during any rollback and preserve a verified copy of all newer staff data.
