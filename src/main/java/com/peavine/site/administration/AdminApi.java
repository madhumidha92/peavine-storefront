package com.peavine.site.administration;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value="/admin/api",consumes="application/json")
public class AdminApi {
    private final CatalogOverview catalog;
    private final AccountService accounts;
    public AdminApi(CatalogOverview catalog,AccountService accounts) {
        this.catalog=catalog;
        this.accounts=accounts;
    }
    public record Location(UUID store) {}

    @PostMapping("/overview")
    Map<String,Object> overview(@RequestAttribute UUID staff,@RequestBody Location location) {
        return catalog.overview(staff,location.store());
    }
    @PostMapping("/products")
    Map<String,Object> products(@RequestAttribute UUID staff,@RequestBody CatalogOverview.Query query) {
        return catalog.products(staff,query);
    }
    @PostMapping("/detail")
    Map<String,Object> detail(@RequestAttribute UUID staff,@RequestBody CatalogOverview.Query query) {
        return catalog.detail(staff,query);
    }
    @PostMapping("/users")
    List<Map<String,Object>> users(@RequestAttribute UUID staff,@RequestBody Location location) {
        return accounts.list(staff,location.store());
    }
    @PostMapping("/audit")
    List<Map<String,Object>> audit(@RequestAttribute UUID staff,@RequestBody Location location) {
        return accounts.history(staff,location.store());
    }
    @PostMapping("/change")
    Map<String,Boolean> change(@RequestAttribute UUID staff,@RequestBody AccountService.Change change,
                               HttpServletRequest request) {
        accounts.change(staff,change,request);
        return Map.of("saved",true);
    }
}
