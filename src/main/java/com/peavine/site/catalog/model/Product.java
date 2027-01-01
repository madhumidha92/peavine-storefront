package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="products")
public class Product extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @Column(updatable=false) private String slug;
    private UUID brandId;
    private String name;
    private String style;
    private String description;
    private String sizeLabel;
    private String referenceGtin;
    private boolean active;

    protected Product() {}

    public UUID id() { return id; }
    public String name() { return name; }

    public void rename(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Product name required");
        this.name = name.strip();
    }
}
