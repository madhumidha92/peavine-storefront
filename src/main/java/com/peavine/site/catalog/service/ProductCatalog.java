package com.peavine.site.catalog.service;

import com.peavine.site.catalog.api.CatalogItem;
import com.peavine.site.catalog.persistence.CatalogRepository;
import com.peavine.site.catalog.persistence.CatalogRepository.Entry;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly=true, timeout=3)
public class ProductCatalog {
    private final CatalogRepository repository;
    private final String store;

    public ProductCatalog(CatalogRepository repository, @Value("${peavine.store-code}") String store) {
        this.repository = repository;
        this.store = store;
    }

    public boolean ready() { return repository.storeReady(store); }

    // The Phase 1 cart sends display names. Reject an ambiguous name rather than picking a package.
    public boolean containsAll(Set<String> names) {
        return !names.isEmpty() && repository.resolve(store, names).size() == names.size();
    }

    public List<CatalogItem> products() {
        return repository.entries(store).stream().map(ProductCatalog::item).toList();
    }

    private static CatalogItem item(Entry e) {
        var photo = e.getStorageKey() == null ? null : new CatalogItem.Photo(
            e.getStorageKey(), e.getSourceUrl(), e.getLicenseUrl(), e.getCredit(), e.getAltText());
        return new CatalogItem(e.getSlug(), e.getName(), e.getCategory(),
            e.getStyle() == null ? "" : e.getStyle(), e.getDescription() == null ? "" : e.getDescription(),
            e.getAliases(), e.getSizeLabel(), e.getReferenceGtin(), photo, e.getTitle(),
            e.getMetaDescription(), e.getIndexable());
    }
}
