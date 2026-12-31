# PostgreSQL design proposal

## Current implementation

[ProductCatalog.java](../src/main/java/com/peavine/site/ProductCatalog.java) creates one table when JDBC_URL is present. The products table has a text slug primary key, required JSONB info and a visible boolean defaulting to true. A check compares the embedded slug with the key but a missing JSON key can yield SQL NULL and pass the check. On startup the bundled array supplies missing slugs only. Deleting a seed row makes it return on restart. Retire it with visible=false. Existing edits survive reseeding. There is no migration history, pool, order storage or separate price or inventory table.

## Proposed relationships

This diagram describes future migrations. Each association represents a foreign key except the logical audit target. Optional links allow unknown brands, manual updates and system actions.

```mermaid
erDiagram
    brands o|--o{ products : identifies
    products ||--o{ product_variants : packages
    products ||--o{ product_images : displays
    products ||--o{ product_categories : classified
    categories ||--o{ product_categories : groups
    categories o|--o{ categories : parent
    products ||--o| product_seo : describes
    products ||--o{ product_aliases : matches
    stores ||--o{ store_inventory : holds
    product_variants ||--o{ store_inventory : counted
    stores ||--o{ product_prices : charges
    product_variants ||--o{ product_prices : priced
    stores ||--o{ inventory_sync_logs : receives
    inventory_sync_logs ||--o{ import_rows : stages
    product_variants o|--o{ import_rows : matched
    stores ||--o{ pickup_orders : fulfills
    pickup_orders ||--|{ pickup_order_items : contains
    product_variants ||--o{ pickup_order_items : requested
    pickup_orders ||--|{ pickup_status_history : transitions
    pickup_orders ||--o{ notification_outbox : triggers
    admin_users o|--o{ pickup_status_history : records
    admin_users o|--o{ inventory_sync_logs : initiates
    admin_users ||--o{ admin_store_roles : assigned
    stores ||--o{ admin_store_roles : scopes
    admin_users o|--o{ audit_logs : acts
```

## Keys and constraints

Unless a composite primary key is specified, use a generated bigint identity primary key named id. Use matching FK types, required values unless marked optional, created_at and updated_at as timestamptz on mutable tables, and immutable event timestamps on history. Index foreign keys in their access order. Restrict deletion of referenced business records. Use active flags and optimistic locking for contested writes.

| Relation | Principal columns and constraints |
| --- | --- |
| stores | Unique stable store_code, name, address lines, city, region, postal code as text, country, phone, IANA time zone and active. Store regular hours separately by store, local weekday and interval. |
| brands, categories | Each has a unique slug, name and active. Categories have an optional parent_id referencing categories. Reject cycles. |
| products | Unique immutable slug, name, optional brand_id, description, style, active and review state. Preserve the reference name even when brand is unknown. |
| product_categories | Composite PK (product_id, category_id), is_primary. Unique partial index for one primary per product. Also index (category_id, product_id). |
| product_aliases | Composite PK (product_id, normalized_alias), original spelling. Keep search terms distinct from identifiers. |
| product_variants | product_id, optional unique internal SKU, optional unique UPC as text, size value and unit, pack count, active and verification state. Validate digit strings without dropping zeros, positive known amounts and counts. Retain raw package labels where parsing is uncertain. |
| product_images | product_id, private object key, SHA-256, dimensions, MIME type, source, credit, license URL, rights status, sort_order and is_primary. Unique (product_id, digest) and one primary per product via partial index. Store rendition keys and dimensions by (image_id, target_size). |
| product_seo | product_id as PK and FK, optional title, description, social image reference and indexing controls. Derive canonical from stable route. |
| store_inventory | Composite PK (store_id, variant_id), quantity, observed_at, verified_at, expires_at, source and optional sync reference. Missing or unverified means unknown. Validate units and quarantine unexpected negative counts pending POS policy. |
| product_prices | store_id, variant_id, amount numeric(12,2), currency char(3), valid_from, optional valid_to, verified_at, source and optional sync reference. Reject negative amounts, overlapping intervals and reversed dates. Index (store_id, variant_id, valid_from DESC). |
| inventory_sync_logs | store_id, source, import mode, content digest, mapping version, idempotency key, optional initiating admin, status, row counts, start and finish. Unique applied key per store and source. Dry runs must never consume an apply key. |
| import_rows | Composite PK (sync_id, row_number), original UPC text, optional matched variant_id, parsed values, outcome and error codes. Restrict access and bound retention. |
| pickup_orders | store_id, unique public reference, unique request UUID, request fingerprint, protected name, phone, email, age acknowledgment time and status. Index (store_id, status, created_at). |
| pickup_order_items | order_id, variant_id, quantity, display name and package snapshot. Unique (order_id, variant_id). Preserve historical descriptions. Enforce line quantity 1–12 and transactional limits of 12 lines and 24 units. |
| pickup_status_history | order_id, previous and new status, occurred_at, optional admin_id and reason. Append the initial Pending event and every subsequent transition in the order transaction. |
| notification_outbox | order_id, channel, event key, status, attempts, next_attempt_at and optional provider reference. Unique (order_id, channel, event key). Index due unsent jobs. Avoid duplicating contact data. |
| admin_users, admin_store_roles | Unique normalized login, password hash, enabled and session revision. Role assignments use PK (admin_id, store_id, role). Enforce permissions per operation. |
| audit_logs | Optional admin_id, action, entity type and identifier, correlation ID, redacted change details and occurred_at. Append-only. Index target and time. |

Status flow runs Pending → Confirmed → Ready for pickup → Completed. Permit Cancelled from nonterminal states. Require staff confirmation and physical ID checks before completion. Keep customer fields subject to documented deletion and retention rules.

## Migration and search

1. Back up the actual volume and restore to an isolated database. Compare the live rows with the seed by slug, including hidden and extra rows. Inventory unknown JSON fields. Reject conflicts with an actionable report. No silent overwrites.
2. Establish an explicit Flyway baseline for a verified legacy schema. Support empty installs separately. Disable startup DDL and reseeding at cutover. Keep the old table under a legacy name. Backfill reference rows, aliases, categories and licensed image links by stable slug. Preserve original JSON for reconciliation. Import store facts only after business confirmation.
3. Never infer a sellable package from a display name. Keep unresolved products searchable without creating fictitious variants, UPCs, inventory or prices. Map existing per-tab names to stable products. Retain the current inquiry workflow while variants are unresolved. Require an explicit package match before switching to variant-based orders.
4. Test repeat startup, visibility, edits, orphan counts, historical URLs, photos, all seed records and live-only rows. Rehearse rollback before changing reads. Keep a write freeze during final reconciliation or capture and replay changes before rollback. Retire legacy data only after sign-off.
5. Maintain a rebuildable search projection with weighted tsvector for names, brands, styles, categories, aliases and packages. Use GIN on the vector, pg_trgm GIN on normalized names and aliases, and B-tree on UPC. Rank exact identifiers and names before prefix, full-text and fuzzy matches. Filter active rows, bound query length and page size, and use stable ID tie-breakers. Test Hoegarden, accents, package sizes and false positives. Benchmark with EXPLAIN ANALYZE before adding more indexes.
