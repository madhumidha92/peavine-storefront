package com.peavine.site.store.model;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name="store_special_hours")
public class SpecialHours extends Versioned {
    @Embeddable public record Key(UUID storeId, LocalDate localDate) implements java.io.Serializable {}
    @EmbeddedId private Key id;
    private LocalTime opens;
    private LocalTime closes;
}
