package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="product_identifiers")
public class ProductIdentifier extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private UUID variantId;
    private String kind;
    private String barcode;
}
