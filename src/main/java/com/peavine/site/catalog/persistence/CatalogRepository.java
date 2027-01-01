package com.peavine.site.catalog.persistence;

import com.peavine.site.catalog.model.Product;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface CatalogRepository extends Repository<Product, UUID> {
    interface Entry {
        String getSlug();
        String getName();
        String getCategory();
        String getStyle();
        String getDescription();
        String getAliases();
        String getSizeLabel();
        String getReferenceGtin();
        String getStorageKey();
        String getCredit();
        String getLicenseUrl();
        String getSourceUrl();
        String getAltText();
        String getTitle();
        String getMetaDescription();
        boolean getIndexable();
    }

    @Query(value="""
        select e.* from storefront.catalog_entries e join storefront.stores s on s.id=e.store_id
        where s.store_code=:code order by e.slug
        """, nativeQuery=true)
    List<Entry> entries(String code);

    @Query(value="""
        select e.name from storefront.catalog_entries e join storefront.stores s on s.id=e.store_id
        where s.store_code=:code and e.name in (:names) group by e.name having count(distinct e.id)=1
        """, nativeQuery=true)
    List<String> resolve(String code, Set<String> names);

    @Query(value="select exists(select from storefront.stores where active and store_code=:code)", nativeQuery=true)
    boolean storeReady(String code);
}
