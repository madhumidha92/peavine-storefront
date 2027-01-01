-- Missing inventory has no row. Unverified, future or expired observations have unknown availability.
create view inventory_availability as
select i.*, verified_at is not null and verified_at<=current_timestamp as verified,
       observed_at<=current_timestamp and current_timestamp<expires_at as fresh,
       case when verified_at<=current_timestamp and current_timestamp<expires_at
            then on_hand-reserved-held end as available_to_sell
from store_inventory i;

create function effective_price(target_store uuid,target_variant uuid,at_time timestamptz)
returns setof product_prices language sql stable as $$
    select p.* from storefront.product_prices p
    where store_id=target_store and variant_id=target_variant
      and verified_at<=at_time and valid_from<=at_time and (valid_to is null or at_time<valid_to)
    order by (kind='PROMOTION') desc, valid_from desc limit 1
$$;

create view catalog_entries as
select l.store_id,p.id,p.name,p.slug,p.style,p.description,p.size_label,p.reference_gtin,
       c.name as category,c.slug as category_slug,a.aliases,
       i.storage_key,i.credit,i.source_url,i.license_url,i.alt_text,
       e.title,e.meta_description,coalesce(e.indexable,true) as indexable
from products p
join product_categories pc on pc.product_id=p.id and pc.is_primary
join categories c on c.id=pc.category_id and c.active
join store_product_listings l on l.product_id=p.id and l.visible
join stores s on s.id=l.store_id and s.active
left join (select product_id,string_agg(alias,' ' order by position,alias) aliases
           from product_aliases group by product_id) a on a.product_id=p.id
left join product_images i on i.product_id=p.id and i.variant_id is null and i.active
                         and i.is_primary and i.provider='LOCAL'
left join product_seo e on e.product_id=p.id
where p.active;
