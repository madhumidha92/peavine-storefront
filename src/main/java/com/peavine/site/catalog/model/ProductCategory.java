package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="product_categories")
public class ProductCategory extends Versioned {
    @Embeddable public record Key(UUID productId, UUID categoryId) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private Boolean isPrimary;
}
