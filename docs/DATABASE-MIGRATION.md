# Installation and upgrade through staff email verification

## Existing Phase 3 databases

Back up and verify the database first. Keep LEGACY_UPGRADE=false, keep all existing secrets and update Spring and Next together. [V6](../src/main/resources/db/migration/V6__staff_email_verification.sql) adds a nullable email verification timestamp, a single-factor constraint and an initially empty challenge table. It preserves staff, grants, existing app enrollments and catalog records. Confirm version 6 succeeded in the history query below. Configure [staff email](STAFF-EMAIL.md) before the next sign-in. Do not rerun bootstrap. An older binary cannot recognize verified email accounts. Prefer a forward fix. For rollback follow the isolated restore procedure and reconcile accepted writes.

## Existing Phase 2 databases

Back up and verify the complete database before applying V5. Keep LEGACY_UPGRADE=false. Start the updated API with the same database and check the history query below. V5 creates six empty staff tables and the audit protection trigger without changing the catalog. On empty or Phase 1 databases the same V5 runs after V1–V4. The legacy checks and rehearsal results below describe the original catalog transition. Configure an independent ADMIN_MFA_KEY and initialize the owner separately using [the staff guide](ADMINISTRATION.md). Never baseline or delete history to repeat initialization.

```sql
select version,description,success from storefront.flyway_schema_history order by installed_rank;
select count(*) from storefront.admin_users;
```


## Phase 2 preflight record

Before writing the migration we inspected the PostgreSQL 17.12 Phase 1 test volume. Its only application relation was public.products with slug text PRIMARY KEY, info jsonb NOT NULL and visible boolean NOT NULL DEFAULT true. The sole check compares info ->> 'slug' to slug. It allows a missing embedded key. All 343 rows had slug, name, category, style and description. One contained the text alias field. The source had 15 categories and no hidden rows. An isolated pg_dump -Fc and pg_restore into p2legacy reproduced all 343 distinct slugs and the same ordered content and visibility checksum. We also provisioned an empty p2fresh. Neither is a production database.

## Decision before cutover

Use a dedicated storefront schema with its own Flyway history. Do not baseline public or enable baselineOnMigrate. Inspect public before installing. Accept an empty installation or an explicitly authorized, structurally validated Phase 1 table. Reject unknown schemas and stop on ambiguous inputs. Keep public.products intact for reconciliation, use a write freeze and retain a separate verified dump. Existing rows are authoritative, even if the table is empty. Never union seed rows into a legacy database.

On a new installation load the reference file once. On upgrade join image metadata to the frozen seed by slug after resolving the original manifest names at migration time. Preserve each edited display name and the original slug. Keep aliases verbatim. Never infer packages, brand, sale status, UPC, stock or price from a name or photo. Preserve unknown attributes in the legacy table and report them. Require successful reconciliation before switching traffic.

## Migration inventory

| Version | Responsibility |
| --- | --- |
| [V1](../src/main/resources/db/migration/V1__validate_source.sql) | Check PostgreSQL 17, schema, public relations and authorization. Lock the Phase 1 source for reading. Verify columns, nullability, constraints, default, slug and required JSON types and visible name uniqueness. |
| [V2](../src/main/resources/db/migration/V2__catalog_and_store_tables.sql) | Install btree_gist, 15 tables, constraints, indexes, update triggers, one verified store and seven hours rows. |
| [V3](../src/main/java/db/migration/V3__Import_catalog.java) | Read frozen seed and attribution resources once, hash local image bytes and execute [set-based import](../src/main/resources/db/import/v3.sql) using transaction-local temporary inputs. Abort on reconciliation failure. |
| [V4](../src/main/resources/db/migration/V4__read_models.sql) | Create catalog_entries, inventory_availability and effective_price. |

[V5](../src/main/resources/db/migration/V5__staff_security.sql) adds administrative users, grants, sessions, recovery digests, rate limits and append-only audit events.

Flyway creates its history in storefront and groups pending migrations in one transaction. Schema and history infrastructure may remain after a failed attempt. Hibernate validates mappings at startup. Never use clean, repair or a baseline to bypass failures. Preserve historical migration scripts, V3 Java, static/catalog.json, static/catalog-photos.json and referenced images. V3 checksums the two manifests and import SQL. Use forward migrations for corrections.

## Local installation

Use a dedicated PostgreSQL 17 database with permission to create a schema and install btree_gist. Check [local configuration](DEVELOPMENT.md). On a **new** Compose project with a fresh volume and LEGACY_UPGRADE=false run these commands.

```sh
docker compose up --build -d --wait --wait-timeout 150
docker compose exec db psql -U peavine -d peavine
```

For a **legacy** rehearsal restore to an isolated database first. See [recovery](DATABASE-RECOVERY.md). Keep the old stack on its existing source while validating a candidate. Freeze catalog edits before the final dump. Do not restart a Phase 1 writer against the candidate. Keep external submission providers disabled on the candidate. Compare the following with the preflight record before starting Spring.

```sql
show server_version;
\dn
\dt *.*
\d+ public.products
select count(*),count(distinct slug),count(*) filter(where not visible) from public.products;
select k,jsonb_typeof(info->k),count(*) from public.products
cross join lateral jsonb_object_keys(info) k group by 1,2 order by 1,2;
```

Inspect any extra schemas, routines, extensions, types, privileges and triggers manually. V1 checks public relations and expected source shape. It is not a security check for arbitrary database objects. Reject unrelated databases. If a required name or department is missing, slugs conflict, or normalized department paths collide, stop for owner review. Retain original records. Correct a staging copy only after agreeing a mapping.

On a reviewed restored copy using the direct Java setup, supply the isolated JDBC_URL and DB_PASSWORD privately.

```sh
LEGACY_UPGRADE=true java -jar target/peavine-site-1.0.0.jar
```

Alternatively, for an isolated Compose project whose peavine database already contains the restored source, run the following. The second invocation removes authorization after validation. Subsequent restarts read Flyway history. Check that the project and volume are the intended copies.

```sh
LEGACY_UPGRADE=true docker compose up --build -d --wait --wait-timeout 150
docker compose exec db psql -U peavine -d peavine
# Run the SQL below and review results before continuing.
LEGACY_UPGRADE=false docker compose up -d --wait --wait-timeout 150
curl -fsS http://localhost:3000/api/health/ready
```

Only switch a reviewed environment to the new pair of web and API builds together. Route submissions to one active stack. Expire old snapshots and check links, age gate and cart. Keep the old environment and dump isolated for rollback. Single-stack restarts can interrupt product requests. Next can still serve the homepage without Spring.

## Mapping and reconciliation

| Source | Destination |
| --- | --- |
| public.products.slug | Permanent products.slug with a new UUID. Missing nested slug uses the table key. |
| name, style, description, size, gtin | products.name, style, description, size_label and reference_gtin. Missing optional fields remain NULL. DTOs use empty style and description for compatibility. |
| category | Distinct categories.name and deterministic slug, one primary product_categories row. |
| aliases | Verbatim term or ordered array of distinct terms in product_aliases. First occurrence wins for duplicates. |
| visible | store_product_listings.visible for PEAVINE-001. Hidden products remain in the master. |
| Frozen photo manifest | Resolve original name to seed slug once, then look up the migrated UUID, including renamed rows. Store attribution and digest. Deleted slugs get no link. |
| Other JSON including custom media | Keep the entire original in public.products. Review unknown keys manually before publication. No arbitrary custom attribute is served automatically. |

Run on both paths.

```sql
set search_path=storefront,public;
select version,description,success from flyway_schema_history order by installed_rank;
select (select count(*) from products) products,(select count(*) from categories) departments,
       (select count(*) from product_categories) memberships,(select count(*) from product_aliases) aliases,
       (select count(*) from product_images) images,(select count(*) from store_product_listings) listings,
       (select count(*) from catalog_entries) visible,(select count(*) from stores) stores,
       (select count(*) from store_hours) hours,(select count(*) from product_variants) variants,
       (select count(*) from store_inventory) inventory,(select count(*) from product_prices) prices;
```

Run on upgrades only. The comparison uses Phase 1 text aliases. Review array inputs separately against ordered alias rows, including any collapsed duplicates. Investigate every unexpected key and every difference.

```sql
select count(*) as legacy, count(distinct slug) as slugs,
       count(*) filter(where not visible) as hidden from public.products;
select key,count(*) from public.products cross join lateral jsonb_object_keys(info) key
where key not in ('slug','name','style','category','description','aliases','size','gtin') group by key;
with actual as (
 select p.slug,p.name,p.style,p.description,p.size_label,p.reference_gtin,c.name as category,l.visible,
        (select string_agg(alias,' ' order by position,alias) from storefront.product_aliases
         where product_id=p.id) as aliases
 from storefront.products p
 left join storefront.product_categories pc on pc.product_id=p.id and pc.is_primary
 left join storefront.categories c on c.id=pc.category_id
 left join storefront.store_product_listings l on l.product_id=p.id
   and l.store_id=(select id from storefront.stores where store_code='PEAVINE-001')
)
select count(*) as differences from public.products o full join actual a using(slug)
where o.slug is null or a.slug is null or
 (o.info->>'name',o.info->>'style',o.info->>'description',o.info->>'category',o.visible,
  o.info->>'size',o.info->>'gtin',o.info->>'aliases')
 is distinct from
 (a.name,a.style,a.description,a.category,a.visible,a.size_label,a.reference_gtin,a.aliases);
```

| Rehearsal | Before | After |
| --- | --- | --- |
| Empty installation | 0 domain tables | 343 products and listings, 15 departments, 343 memberships, 1 alias row, 53 image links, 1 store, 7 hours |
| Restored Phase 1 copy | 343 distinct slugs, 343 visible, 15 departments, 1 alias field, 53 external photo mappings | Same counts as fresh. Zero field differences and zero unmapped keys. Original 343 rows retained. |
| Edited test dump | 344 products including one extra, one hidden, one edited and extra JSON | 344 masters, 343 visible, 53 links. Extra property retained in public.products. Rename retained image and URL. |
| Deletion test | 343 then 342 | 342 after rerun, zero migrations executed |

Neither real reference path creates brands, exceptions, SEO overrides, variants, identifiers, balances or prices. The URI and image checks in [development](DEVELOPMENT.md) cover all original products. Adjust expectations explicitly for reviewed changes in a legacy installation.
