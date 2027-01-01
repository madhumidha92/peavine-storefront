package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="product_aliases")
public class ProductAlias extends Versioned {
    @Embeddable public record Key(UUID productId, String alias) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private Integer position;
}
