package com.peavine.site.administration;

import java.util.*;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.type.LogicalType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(value="/admin/api",consumes="application/json")
public class AdminApi {
    private final CatalogOverview catalog;
    private final AccountService accounts;
    private final CatalogEditor editor;
    // Strict decoding is local to the editor. Omitted versions must never default to zero.
    private static final ObjectReader EDIT=JsonMapper.builder()
        .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
        .withCoercionConfig(LogicalType.Textual, c -> c
            .setCoercion(CoercionInputShape.Integer,CoercionAction.Fail)
            .setCoercion(CoercionInputShape.Float,CoercionAction.Fail)
            .setCoercion(CoercionInputShape.Boolean,CoercionAction.Fail))
        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
        .build().readerFor(CatalogEditor.Change.class);

    public AdminApi(CatalogOverview catalog,AccountService accounts,CatalogEditor editor) {
        this.editor=editor;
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
    @PostMapping("/edit")
    Map<String,Boolean> edit(@RequestAttribute UUID staff,@RequestBody byte[] body,HttpServletRequest request) {
        if (body.length>12000) throw new IllegalArgumentException();
        CatalogEditor.Change change;
        try { change=EDIT.readValue(body); }
        catch (java.io.IOException invalid) { throw new IllegalArgumentException(); }
        if (change==null) throw new IllegalArgumentException();
        editor.save(staff,change,request);
        return Map.of("saved",true);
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
