package com.peavine.site.store.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name="store_hours")
public class StoreHours extends Versioned {
    @Embeddable public record Key(UUID storeId, Short isoDay) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private LocalTime opens;
    private LocalTime closes;
}
