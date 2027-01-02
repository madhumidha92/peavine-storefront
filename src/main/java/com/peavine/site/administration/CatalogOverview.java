package com.peavine.site.administration;

import com.peavine.site.authorization.Access;
import java.util.*;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true,timeout=5)
public class CatalogOverview {
    private final NamedParameterJdbcTemplate db;
    private final Access access;
    private final CatalogEditor editor;

    public CatalogOverview(NamedParameterJdbcTemplate db,Access access,CatalogEditor editor) {
        this.db=db;
        this.access=access;
        this.editor=editor;
    }

    public record Query(UUID store,UUID product,String search,String category,String brand,
                        Boolean active,Boolean photo,Boolean inventory,String sort,int page) {}

    private static final String ROWS="""
        with items as (
          select p.id,p.slug,p.name,p.active,p.style,p.description,l.visible,l.carried,l.allocated,l.restricted,
              b.name brand,c.name category,i.storage_key image,i.credit,i.source_url,i.license_url,
              exists(select from storefront.product_images m where m.product_id=p.id and m.active) photo,
              v.variants,v.priced,v.verified,v.sellable
          from storefront.store_product_listings l
          join storefront.products p on p.id=l.product_id
          left join storefront.brands b on p.brand_id=b.id
          left join storefront.product_categories pc on pc.product_id=p.id and pc.is_primary
          left join storefront.categories c on c.id=pc.category_id
          left join storefront.product_images i on i.product_id=p.id and i.active and i.is_primary
              and i.variant_id is null and i.provider='LOCAL'
          cross join lateral (
              select count(*) variants,count(price.id)>0 priced,count(a.available_to_sell)>0 verified,
                  count(*) filter(where price.id is not null and a.available_to_sell is not null)>0 sellable
              from storefront.product_variants pv
              left join storefront.inventory_availability a on a.variant_id=pv.id and a.store_id=l.store_id
              left join lateral storefront.effective_price(l.store_id,pv.id,now()) price on true
              where pv.product_id=p.id and pv.active
          ) v
          where l.store_id=:store
        )
        """;

    public Map<String,Object> overview(UUID actor,UUID store) {
        access.require(actor,store);
        var params=Map.of("store",store);
        var result=db.queryForMap(ROWS+"""
            select count(*) total,count(*) filter(where active) active,count(*) filter(where not visible) hidden,
              coalesce(sum(variants),0) variants,count(distinct category) categories,count(distinct brand) brands,
              count(*) filter(where photo) photographed,count(*) filter(where not photo) missing,
              count(*) filter(where verified) verified,count(*) filter(where priced) priced,
              count(*) filter(where variants=0) reference,
              count(*) filter(where not sellable or not photo or brand is null or category is null) review,
              coalesce(array_to_string(array_agg(distinct category order by category),chr(31)),'') as departments,
              coalesce(array_to_string(array_agg(distinct brand order by brand),chr(31)),'') as labels
            from items
            """,params);
        for (String key:List.of("departments","labels")) {
            String values=(String)result.get(key);
            result.put(key,values.isEmpty()?List.of():values.split(Character.toString(31)));
        }
        return result;
    }

    public Map<String,Object> products(UUID actor,Query q) {
        access.require(actor,q.store());
        if (q.page()<0 || q.page()>100000 || (q.search()!=null && q.search().length()>160))
            throw new IllegalArgumentException();
        String order=switch(Objects.toString(q.sort(),"")) {
            case "reverse" -> "name desc";
            case "category" -> "category,name";
            case "brand" -> "brand,name";
            case "variants" -> "variants desc,name";
            default -> "name";
        };
        var params=new MapSqlParameterSource("store",q.store()).addValue("offset",q.page()*20);
        var where=new StringBuilder(" from items where true");
        if (q.search()!=null) {
            where.append(" and strpos(lower(name),lower(:search))>0");
            params.addValue("search",q.search().strip());
        }
        filter(where,params,"category",q.category());
        filter(where,params,"brand",q.brand());
        filter(where,params,"active",q.active());
        filter(where,params,"photo",q.photo());
        filter(where,params,"verified",q.inventory());
        var rows=db.queryForList(ROWS+"select items.*,count(*) over() as matches"+where+
            " order by "+order+",id limit 20 offset :offset",params);
        return Map.of("items",rows,"total",rows.isEmpty()?db.queryForObject(ROWS+"select count(*)"+where,params,Long.class):
            rows.getFirst().get("matches"));
    }

    private void filter(StringBuilder sql,MapSqlParameterSource params,String field,Object value) {
        if (value==null || "".equals(value)) return;
        sql.append(" and ").append(field).append("=:").append(field);
        params.addValue(field,value);
    }

    @Transactional(readOnly=true,timeout=5,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String,Object> detail(UUID actor,Query q) {
        var role=access.require(actor,q.store());
        if (q.product()==null) throw new IllegalArgumentException();
        var params=Map.of("store",q.store(),"product",q.product());
        var items=db.queryForList(ROWS+"select * from items where id=:product",params);
        if (items.isEmpty()) throw new org.springframework.security.access.AccessDeniedException("Outside catalog");
        var packages=db.queryForList("""
            select v.id,v.active,v.sku,v.pack_quantity,v.package_type,v.container_type,v.unit_volume,v.unit_measure,
             v.vintage,a.available_to_sell,a.fresh,a.verified,p.amount,p.currency,p.kind,
             (select string_agg(b.barcode,', ' order by b.barcode) from storefront.product_identifiers b
                 where b.variant_id=v.id) barcodes
            from storefront.product_variants v
            join storefront.store_product_listings l on l.product_id=v.product_id and l.store_id=:store
            left join storefront.inventory_availability a on a.variant_id=v.id and a.store_id=l.store_id
            left join lateral storefront.effective_price(l.store_id,v.id,now()) p on true
            where v.product_id=:product order by v.sku,v.id
            """,params);
        return Map.of("item",items.getFirst(),"packages",packages,
            "editor",editor.state(actor,q.store(),q.product(),role,false));
    }
}
