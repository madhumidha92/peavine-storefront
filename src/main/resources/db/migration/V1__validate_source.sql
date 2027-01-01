-- Never baseline an arbitrary schema. Flyway owns only storefront.
do $guard$
declare
    legacy regclass := to_regclass('public.products');
    authorized boolean := '${legacyUpgrade}'::boolean;
begin
    if current_schema <> 'storefront' or current_setting('server_version_num')::int / 10000 <> 17 then
        raise exception 'Expected PostgreSQL 17 and storefront schema';
    end if;
    if exists (select from pg_class c join pg_namespace n on n.oid=c.relnamespace
               where n.nspname='public' and c.relkind in ('r','p','v','m','f','S')
               and c.oid is distinct from legacy) then
        raise exception 'Unexpected public relations, inspect before installing';
    end if;
    if authorized <> (legacy is not null) then
        raise exception 'Legacy authorization and public.products presence disagree';
    end if;
    if legacy is null then return; end if;

    if not exists (select from pg_class where oid=legacy and relkind='r' and not relrowsecurity)
       or exists (select from pg_inherits where inhparent=legacy or inhrelid=legacy) then
        raise exception 'Expected ordinary Phase 1 table';
    end if;
    lock table public.products in share mode;
    if (select array_agg(attname::text || ':' || atttypid::regtype::text order by attname)
        from pg_attribute where attrelid=legacy and attnum>0 and not attisdropped)
        is distinct from array['info:jsonb','slug:text','visible:boolean']
       or exists (select from pg_attribute where attrelid=legacy and attnum>0 and not attisdropped
                  and (not attnotnull or attgenerated <> ''))
       or (select count(*) from pg_constraint where conrelid=legacy and contype in ('c','p','u','f','x')) <> 2
       or not exists (select from pg_constraint where conrelid=legacy
                      and pg_get_constraintdef(oid)='PRIMARY KEY (slug)')
       or not exists (select from pg_constraint where conrelid=legacy and convalidated
                      and pg_get_constraintdef(oid)='CHECK (((info ->> ''slug''::text) = slug))')
       or not exists (select from pg_attrdef d join pg_attribute a on a.attrelid=d.adrelid and a.attnum=d.adnum
                      where d.adrelid=legacy and a.attname='visible' and pg_get_expr(d.adbin,d.adrelid)='true') then
        raise exception 'Unexpected Phase 1 columns, defaults or constraints';
    end if;
    if exists (select from public.products
               where slug !~ '^[a-z0-9-]+$' or jsonb_typeof(info) <> 'object'
                  or (info ? 'slug' and info->>'slug' is distinct from slug)
                  or jsonb_typeof(info->'name') is distinct from 'string' or btrim(info->>'name')=''
                  or jsonb_typeof(info->'category') is distinct from 'string' or btrim(info->>'category')=''
                  or jsonb_typeof(info->'aliases') not in ('string','array','null'))
       or exists (select from public.products where visible group by info->>'name' having count(*)>1) then
        raise exception 'Invalid or ambiguous Phase 1 data, reconcile before retry';
    end if;
end
$guard$;
