package com.peavine.site.catalog.api;

import com.peavine.site.catalog.service.ProductCatalog;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogController {
    private final ProductCatalog catalog;

    public CatalogController(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/catalog.json")
    public List<CatalogItem> items() { return catalog.products(); }

    // Legacy consumers expect a name-keyed map. The association is already resolved by product UUID.
    @GetMapping("/catalog-photos.json")
    public Map<String,CatalogItem.Photo> photos() {
        return items().stream().filter(p -> p.photo()!=null)
            .collect(Collectors.toMap(CatalogItem::name, CatalogItem::photo));
    }
}
