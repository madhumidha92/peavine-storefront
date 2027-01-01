-- Only run in a disposable migrated database. No reference items or stores touched.
begin;
set local search_path=storefront,public;
insert into stores(id,store_code,name,street,city,state,postal_code,country,timezone,currency,phone)
select ('00000000-0000-0000-0000-00000000000'||n)::uuid,'BENCH-'||n,'Test','Test','Test','NV',
       '00000','US','America/Los_Angeles','USD','test' from generate_series(1,2) n;

insert into products(slug,name) select 'bench-'||n,'Fixture '||n from generate_series(1,5000) n;
create temp table fixture on commit drop as
select p.id as product_id,gen_random_uuid() as variant_id,n
from generate_series(1,20000) n join products p on p.slug='bench-'||((n-1)/4+1);
insert into product_variants(id,product_id,sku)
select variant_id,product_id,'BENCH-'||n from fixture;
insert into product_identifiers(variant_id,kind,barcode)
select variant_id,'UPC',lpad(n::text,12,'0') from fixture;
insert into store_inventory(store_id,variant_id,on_hand,reserved,held,source,observed_at,verified_at,expires_at)
select s.id,f.variant_id,9,1,1,'fixture',now(),now(),now()+interval '1 hour'
from stores s cross join fixture f where s.store_code in ('BENCH-1','BENCH-2');
insert into product_prices(store_id,variant_id,kind,amount,source,verified_at,valid_from)
select s.id,f.variant_id,'REGULAR',10,'fixture',now(),now()
from stores s cross join fixture f where s.store_code in ('BENCH-1','BENCH-2');

analyze product_variants;
analyze product_identifiers;
analyze store_inventory;
analyze product_prices;
explain (analyze,buffers)
select id from product_variants where sku='BENCH-19999';
explain (analyze,buffers)
select i.available_to_sell from product_identifiers b join inventory_availability i using(variant_id)
where b.barcode='000000019999' and i.store_id='00000000-0000-0000-0000-000000000001';
explain (analyze,buffers)
select price.amount from product_variants v cross join lateral
    effective_price('00000000-0000-0000-0000-000000000001',v.id,now()) price
where v.sku='BENCH-19999';
rollback;
