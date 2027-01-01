-- All merchandise and both stores here are synthetic, isolated by Testcontainers.
set search_path=storefront,public;
do $$
declare
    a uuid := gen_random_uuid();
    b uuid := gen_random_uuid();
    product uuid := gen_random_uuid();
    single_unit uuid := gen_random_uuid();
    multipack uuid := gen_random_uuid();
    t timestamptz := '2030-01-01T00:00Z';
begin
    insert into stores(id,store_code,name,street,city,state,postal_code,country,timezone,currency,phone)
        select id,id::text,'Fixture','Test','Test','NV','00000','US','America/Los_Angeles','USD','test'
        from unnest(array[a,b]) id;
    insert into products(id,name,slug) values(product,'Fixture','fixture');
    insert into product_variants(id,product_id,sku,container_type,pack_quantity)
        values(single_unit,product,'TEST1','bottle',1),(multipack,product,'TEST2','can',12);
    insert into product_identifiers(variant_id,kind,barcode) values(single_unit,'UPC','000000000012');
    assert (select barcode from product_identifiers where variant_id=single_unit)='000000000012';
    begin
        insert into product_variants(product_id,sku) values(product,'TEST1');
        raise exception 'Duplicate SKU accepted';
    exception when unique_violation then null; end;
    begin
        insert into product_identifiers(variant_id,kind,barcode) values(multipack,'GTIN','000000000012');
        raise exception 'Duplicate barcode accepted';
    exception when unique_violation then null; end;
    insert into store_product_listings(store_id,product_id,carried,restricted,allocated,visible)
        values(a,product,true,true,true,true),(b,product,null,false,false,false);
    assert (select restricted and allocated and visible from store_product_listings where store_id=a);
    assert (select carried is null and not visible from store_product_listings where store_id=b);
    assert not exists(select from inventory_availability where variant_id=single_unit);
    insert into store_inventory(store_id,variant_id,on_hand,reserved,held,source,observed_at,verified_at,expires_at)
        values(a,single_unit,20,5,2,'fixture',now(),now(),now()+interval '1 day'),
              (b,single_unit,0,0,0,'fixture',now(),now(),now()+interval '1 day'),
              (a,multipack,10,0,0,'fixture',now()-interval '2 days',now()-interval '1 day',now()),
              (b,multipack,10,0,0,'fixture',now(),null,now()+interval '1 day');
    assert (select available_to_sell from inventory_availability where store_id=a and variant_id=single_unit)=13;
    assert (select available_to_sell from inventory_availability where store_id=b and variant_id=single_unit)=0;
    assert (select verified and not fresh and available_to_sell is null from inventory_availability
            where store_id=a and variant_id=multipack);
    assert (select not verified and fresh and available_to_sell is null from inventory_availability
            where store_id=b and variant_id=multipack);
    begin
        update store_inventory set reserved=19 where variant_id=single_unit and store_id=a;
        raise exception 'Over-reservation accepted';
    exception when check_violation then null; end;

    insert into product_prices(store_id,variant_id,kind,amount,source,verified_at,valid_from,valid_to)
        values(a,single_unit,'REGULAR',10,'fixture',t,t,t+interval '2 days'),
              (a,single_unit,'REGULAR',11,'fixture',t,t+interval '2 days',null),
              (a,single_unit,'PROMOTION',8,'fixture',t,t+interval '1 day',t+interval '2 days'),
              (b,single_unit,'REGULAR',9,'fixture',t,t,null),
              (b,multipack,'REGULAR',20,'fixture',null,t,null);
    assert not exists(select from effective_price(b,multipack,t));
    assert not exists(select from effective_price(a,single_unit,t-interval '1 second'));
    assert (select amount from effective_price(a,single_unit,t))=10;
    assert (select amount from effective_price(b,single_unit,t))=9;
    assert (select amount from effective_price(a,single_unit,t+interval '1 day'))=8;
    assert (select amount from effective_price(a,single_unit,t+interval '2 days'))=11;
    begin
        insert into product_prices(store_id,variant_id,kind,amount,source,valid_from)
            values(a,single_unit,'REGULAR',2,'fixture',t);
        raise exception 'Overlapping price accepted';
    exception when exclusion_violation then null; end;
    begin
        update product_prices set amount=-1 where store_id=a;
        raise exception 'Invalid price accepted';
    exception when check_violation then null; end;
    begin
        update product_prices set valid_to=valid_from where store_id=a;
        raise exception 'Empty range accepted';
    exception when check_violation then null; end;
end $$;
