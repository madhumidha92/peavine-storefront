package com.peavine.site.store.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="store_product_listings")
public class StoreListing extends Versioned {
    @Embeddable public record Key(UUID storeId, UUID productId) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private Boolean visible;
    private Boolean carried;
    private Boolean restricted;
    private Boolean allocated;
    private Short minimumAge;
}
