package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name="product_variants")
public class ProductVariant extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private UUID productId;
    private String sku;
    private String packageType;
    private String containerType;
    @Column(precision=12, scale=3)
    private BigDecimal unitVolume;
    private String unitMeasure;
    private Integer packQuantity;
    private Short vintage;
    private Boolean active;
}
