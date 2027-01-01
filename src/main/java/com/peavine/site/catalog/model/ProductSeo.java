package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="product_seo")
public class ProductSeo extends Versioned {
    @Id private UUID productId;
    private String title;
    private String metaDescription;
    private Boolean indexable;
}
