package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="product_images")
public class ProductImage extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private UUID productId;
    private UUID variantId;
    private Boolean isPrimary;
    private Integer displayOrder;
    private String provider;
    private String storageKey;
    private String originalKey;
    private String thumbnailKey;
    private String mediumKey;
    private String largeKey;
    private String altText;
    private String sourceUrl;
    private String licenseUrl;
    private String credit;
    private String sha256;
    private Boolean active;
}
