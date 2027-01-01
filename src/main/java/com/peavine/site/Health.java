package com.peavine.site;
import com.peavine.site.catalog.service.ProductCatalog;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class Health {
    private final ProductCatalog catalog;

    Health(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/api/health/live")
    Map<String,String> live() {
        return Map.of("status", "ok");
    }

    @GetMapping({"/api/health", "/api/health/ready"})
    ResponseEntity<Map<String,String>> ready() {
        boolean ready = catalog.ready();
        return ResponseEntity.status(ready ? 200 : 503)
            .body(Map.of("status", ready ? "ok" : "unavailable"));
    }
}
