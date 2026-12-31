package com.peavine.site;

import com.fasterxml.jackson.databind.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.*;

@RestController
class ProductCatalog {
    private final String url=System.getenv("JDBC_URL");
    private final ObjectMapper mapper;
    private JsonNode items;
    private Set<String> names;
    private long expires;

    ProductCatalog(ObjectMapper mapper) throws Exception {
        this.mapper=mapper;
        String seed;
        try(var stream=new ClassPathResource("static/catalog.json").getInputStream()){
            seed=new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        }
        if(url!=null){
            try(var db=connect();var statement=db.createStatement()){
                statement.execute("create table if not exists products(slug text primary key, info jsonb not null, visible boolean not null default true, check(info->>'slug'=slug))");
                try(var insert=db.prepareStatement("insert into products(slug,info) select p->>'slug',p from jsonb_array_elements(cast(? as jsonb)) as p on conflict(slug) do nothing")){
                    insert.setString(1,seed);
                    insert.executeUpdate();
                }
            }
        }
        load(seed);
        if(url!=null) refresh();
    }
    private Connection connect() throws SQLException {
        return DriverManager.getConnection(url,"peavine",System.getenv("DB_PASSWORD"));
    }
    private void load(String raw) throws Exception {
        var data=mapper.readTree(raw);
        var selected=new HashSet<String>();
        for(var row:data){
            if(!row.path("slug").asText().matches("[a-z0-9-]+")||row.path("name").asText().isBlank()||!selected.add(row.path("name").asText()))
                throw new IllegalArgumentException("Invalid product identifier or name");
        }
        names=selected;
        items=data;
    }
    private void refresh(){
        if(url==null||System.currentTimeMillis()<expires)return;
        try(var db=connect();var q=db.createStatement();
            var result=q.executeQuery("select coalesce(jsonb_agg(info order by slug),'[]'::jsonb)::text from products where visible")){
            result.next();
            load(result.getString(1));
            expires=System.currentTimeMillis()+30000;
        } catch(Exception ex){throw new IllegalStateException("Catalog refresh failed",ex);}
    }
    @GetMapping("/catalog.json")
    public synchronized JsonNode products(){refresh();return items;}
    synchronized boolean contains(String name){refresh();return names.contains(name);}
}
