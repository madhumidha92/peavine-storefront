package com.peavine.site.pricing.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name="product_prices")
public class ProductPrice extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private UUID storeId;
    private UUID variantId;
    @Column(precision=12, scale=2)
    private BigDecimal amount;
    private String currency;
    private String source;
    private String kind;
    private Instant verifiedAt;
    private Instant validFrom;
    private Instant validTo;
}
