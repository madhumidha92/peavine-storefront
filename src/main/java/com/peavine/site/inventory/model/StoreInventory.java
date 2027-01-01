package com.peavine.site.inventory.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="store_inventory")
public class StoreInventory extends Versioned {
    @Embeddable public record Key(UUID storeId, UUID variantId) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private Integer onHand;
    private Integer reserved;
    private Integer held;
    private String source;
    private Instant observedAt;
    private Instant verifiedAt;
    private Instant expiresAt;
}
