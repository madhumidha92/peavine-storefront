# Phase 2 installation and upgrade

## Preflight record

Before writing the migration we inspected the PostgreSQL 17.12 Phase 1 test volume. Its only application relation was public.products with slug text PRIMARY KEY, info jsonb NOT NULL and visible boolean NOT NULL DEFAULT true. The sole check compares info ->> 'slug' to slug. It allows a missing embedded key. All 343 rows had slug, name, category, style and description. One contained the text alias field. The source had 15 categories and no hidden rows. An isolated pg_dump -Fc and pg_restore into p2legacy reproduced all 343 distinct slugs and the same ordered content and visibility checksum. We also provisioned an empty p2fresh. Neither is a production database.

## Decision before cutover

Use a dedicated storefront schema with its own Flyway history. Do not baseline public or enable baselineOnMigrate. Inspect public before installing. Accept an empty installation or an explicitly authorized, structurally validated Phase 1 table. Reject unknown schemas and stop on ambiguous inputs. Keep public.products intact for reconciliation, use a write freeze and retain a separate verified dump. Existing rows are authoritative, even if the table is empty. Never union seed rows into a legacy database.

On a new installation load the reference file once. On upgrade join image metadata to the frozen seed by slug after resolving the original manifest names at migration time. Preserve each edited display name and the original slug. Keep aliases verbatim. Never infer packages, brand, sale status, UPC, stock or price from a name or photo. Preserve unknown attributes in the legacy table and report them. Require successful reconciliation before switching traffic.
