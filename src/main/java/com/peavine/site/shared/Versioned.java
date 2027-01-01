package com.peavine.site.shared;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;

@MappedSuperclass
public abstract class Versioned {
    @Version private long version;
    @Column(insertable=false, updatable=false) private Instant createdAt;
    @Column(insertable=false, updatable=false) private Instant updatedAt;

    public long version() { return version; }
}
