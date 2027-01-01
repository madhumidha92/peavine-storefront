create temporary table v3_source (
    slug text primary key, info jsonb not null, visible boolean not null
) on commit drop;

do $$
begin
    if to_regclass('public.products') is not null then
        insert into v3_source select slug,info,visible from public.products;
    else
        insert into v3_source
        select item->>'slug',item,true from v3_inputs, jsonb_array_elements(seed) item;
    end if;
end $$;

insert into categories(name,slug)
select distinct info->>'category',regexp_replace(lower(info->>'category'),'[^a-z0-9]+','-','g')
from v3_source;

insert into products(slug,name,style,description,size_label,reference_gtin)
select slug,info->>'name',info->>'style',info->>'description',info->>'size',info->>'gtin'
from v3_source;

insert into product_categories(product_id,category_id,is_primary)
select p.id,c.id,true from v3_source src join products p using(slug)
join categories c on c.name=src.info->>'category';

insert into store_product_listings(store_id,product_id,visible)
select s.id,p.id,src.visible from v3_source src join products p using(slug)
cross join stores s where s.store_code='PEAVINE-001';

insert into product_aliases(product_id,alias,position)
select p.id,a.term,min(a.pos)::integer
from v3_source src join products p using(slug)
cross join lateral jsonb_array_elements_text(
    case jsonb_typeof(info->'aliases')
        when 'string' then jsonb_build_array(info->'aliases')
        when 'array' then info->'aliases' else '[]'::jsonb end
) with ordinality a(term,pos)
group by p.id,a.term;

insert into product_images(product_id,is_primary,provider,storage_key,alt_text,source_url,license_url,credit,sha256)
select p.id,true,'LOCAL',photo->>'file',p.name,photo->>'source',photo->>'license',photo->>'credit',photo->>'hash'
from v3_inputs i cross join lateral jsonb_each(i.photos) img(slug,photo)
join products p on p.slug=img.slug;

do $$
begin
    if exists (
        select from v3_source src
        left join products p using(slug)
        left join product_categories pc on pc.product_id=p.id and pc.is_primary
        left join categories c on pc.category_id=c.id
        left join store_product_listings l on l.product_id=p.id
        where p.id is null or l.visible is distinct from src.visible
           or c.name is distinct from src.info->>'category'
           or p.name is distinct from src.info->>'name'
           or p.description is distinct from src.info->>'description'
           or p.style is distinct from src.info->>'style'
    ) or (select count(*) from products) <> (select count(*) from v3_source)
      or (select count(*) from product_images) <>
         (select count(*) from v3_source s cross join v3_inputs i where i.photos ? s.slug)
    then raise exception 'Catalog reconciliation failed'; end if;
end $$;
