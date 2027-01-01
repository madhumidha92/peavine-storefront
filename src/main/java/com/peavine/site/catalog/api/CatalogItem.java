package com.peavine.site.catalog.api;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CatalogItem(String slug, String name, String category, String style, String description,
                          String aliases, String size, String gtin, Photo photo, String seoTitle,
                          String metaDescription, boolean indexable) {
    public record Photo(String file, String source, String license, String credit, String alt) {}
}
