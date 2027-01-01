create extension if not exists btree_gist;

create table stores (
    id uuid primary key default gen_random_uuid(),
    store_code text unique not null, name text not null,
    street text not null, city text not null, state text not null, postal_code text not null,
    country text not null, timezone text not null, phone text not null,
    currency text not null check (currency='USD'),
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table store_hours (
    store_id uuid references stores on delete cascade,
    iso_day smallint check (iso_day between 1 and 7),
    opens time not null, closes time not null check (closes>opens),
    primary key (store_id,iso_day),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table store_special_hours (
    store_id uuid references stores on delete cascade,
    local_date date, opens time, closes time,
    check ((opens is null and closes is null) or (opens is not null and closes is not null and opens<closes)),
    primary key (store_id,local_date),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table brands (
    id uuid primary key default gen_random_uuid(),
    name text not null unique, slug text not null unique,
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table categories (
    id uuid primary key default gen_random_uuid(),
    name text not null unique, slug text not null unique check (slug ~ '^[a-z0-9-]+$'),
    parent_id uuid references categories on delete restrict,
    check (parent_id<>id),
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table products (
    id uuid primary key default gen_random_uuid(),
    slug text unique not null check (slug ~ '^[a-z0-9-]+$'),
    name text not null check (btrim(name)<>''),
    brand_id uuid references brands on delete restrict,
    style text, description text, size_label text, reference_gtin text,
    active boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index products_brand on products(brand_id);
create index products_name on products(name) where active;

create table product_categories (
    product_id uuid references products on delete cascade,
    category_id uuid references categories on delete restrict,
    is_primary boolean not null default false,
    primary key(product_id,category_id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create unique index primary_category on product_categories(product_id) where is_primary;
create index category_members on product_categories(category_id,product_id);

create table product_aliases (
    product_id uuid references products on delete cascade,
    alias text, position integer not null default 0 check(position>=0),
    primary key(product_id,alias),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table product_seo (
    product_id uuid primary key references products on delete cascade,
    title text, meta_description text, indexable boolean not null default true,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table product_variants (
    id uuid primary key default gen_random_uuid(),
    product_id uuid not null references products on delete restrict,
    sku text unique check(btrim(sku)<>''),
    package_type text, container_type text, unit_volume numeric(12,3), unit_measure text,
    pack_quantity integer check(pack_quantity>0), vintage smallint check(vintage between 1000 and 9999),
    active boolean not null default true,
    check ((unit_volume is null) = (unit_measure is null)),
    check (unit_volume>0 and unit_volume<>'NaN'::numeric),
    unique(product_id,id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);

create table product_identifiers (
    id uuid primary key default gen_random_uuid(),
    variant_id uuid not null references product_variants on delete restrict,
    kind text not null check(kind in ('UPC','GTIN')),
    barcode text not null unique,
    check (barcode ~ '^[0-9]+$' and
           ((kind='UPC' and length(barcode) in (8,12)) or
            (kind='GTIN' and length(barcode) in (8,12,13,14)))),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index variant_identifiers on product_identifiers(variant_id);

create table product_images (
    id uuid primary key default gen_random_uuid(),
    product_id uuid not null references products on delete restrict,
    variant_id uuid,
    foreign key (product_id,variant_id) references product_variants(product_id,id) on delete restrict,
    is_primary boolean not null default false, display_order integer not null default 0 check(display_order>=0),
    provider text not null check(provider in ('LOCAL','R2','MINIO')),
    storage_key text not null check(storage_key ~ '^[A-Za-z0-9_-][A-Za-z0-9_./-]*$' and storage_key not like '%..%'),
    original_key text, thumbnail_key text, medium_key text, large_key text,
    alt_text text not null, source_url text not null check(source_url like 'https://%'),
    license_url text not null check(license_url like 'https://%'), credit text not null,
    sha256 text not null check(sha256 ~ '^[0-9a-f]{64}$'),
    active boolean not null default true,
    unique nulls not distinct(product_id,variant_id,sha256),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create unique index primary_image on product_images(product_id,variant_id) nulls not distinct
    where active and is_primary;

-- A reference product may be listed before any sellable package is known.
create table store_product_listings (
    store_id uuid references stores on delete restrict,
    product_id uuid references products on delete restrict,
    visible boolean not null default false,
    carried boolean, restricted boolean not null default false, allocated boolean not null default false,
    minimum_age smallint check(minimum_age>=0),
    primary key(store_id,product_id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index listing_products on store_product_listings(product_id);

create table store_inventory (
    store_id uuid references stores on delete restrict,
    variant_id uuid references product_variants on delete restrict,
    on_hand integer not null check(on_hand>=0),
    reserved integer not null check(reserved>=0),
    held integer not null check(held>=0),
    check(reserved<=on_hand-held),
    source text not null check(btrim(source)<>''),
    observed_at timestamptz not null, verified_at timestamptz, expires_at timestamptz not null,
    check(expires_at>observed_at and (verified_at is null or
          (observed_at<=verified_at and verified_at<expires_at))),
    primary key(store_id,variant_id),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index inventory_expiry on store_inventory(store_id,expires_at);

create table product_prices (
    id uuid primary key default gen_random_uuid(),
    store_id uuid not null references stores on delete restrict,
    variant_id uuid not null references product_variants on delete restrict,
    kind text not null check(kind in ('REGULAR','PROMOTION')),
    amount numeric(12,2) not null check(amount>0 and amount<>'NaN'::numeric),
    currency text not null default 'USD' check(currency='USD'),
    source text not null check(btrim(source)<>''),
    verified_at timestamptz, valid_from timestamptz not null, valid_to timestamptz,
    check(valid_from<valid_to),
    exclude using gist (store_id with =, variant_id with =, kind with =,
        tstzrange(valid_from,valid_to,'[)') with &&),
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now(),
    version bigint not null default 0
);
create index price_history on product_prices(store_id,variant_id,valid_from desc);

create function stamp_update() returns trigger language plpgsql as $$
begin
    new.created_at := old.created_at;
    new.updated_at := clock_timestamp();
    new.version := old.version + 1;
    return new;
end $$;

do $$
declare t text;
begin
    foreach t in array array['stores',
        'store_hours',
        'store_special_hours',
        'brands',
        'categories',
        'products',
        'product_categories',
        'product_aliases',
        'product_seo',
        'product_variants',
        'product_identifiers',
        'product_images',
        'store_product_listings',
        'store_inventory',
        'product_prices']
    loop
        execute format('create trigger stamp before update on %I for each row execute function stamp_update()',t);
    end loop;
end $$;

insert into stores(store_code,name,street,city,state,postal_code,country,timezone,currency,phone)
values ('PEAVINE-001','Peavine Fine Wine & Spirits','4794 N Virginia St','Reno','NV','89506','US',
        'America/Los_Angeles','USD','+17753579631');
insert into store_hours(store_id,iso_day,opens,closes)
select id,d,time '08:00',case when d in (5,6) then time '23:00' else time '22:00' end
from stores cross join generate_series(1,7) as d where store_code='PEAVINE-001';
