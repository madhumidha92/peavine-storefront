package com.peavine.site.catalog.model;
import com.peavine.site.shared.Versioned;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name="brands")
public class Brand extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private String name;
    private String slug;
    private Boolean active;
}
