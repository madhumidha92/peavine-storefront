package com.peavine.site.authentication;

import com.peavine.site.shared.Versioned;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name="admin_users")
public class StaffUser extends Versioned {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    private String email;
    private String displayName;
    private String passwordHash;
    private boolean active=true;
    private boolean mustChange;
    private Instant passwordChangedAt;
    private Instant lastLogin;
    private byte[] sealedSeed;
    private Instant enrollmentStarted;
    private Instant enrolledAt;
    private Instant emailVerifiedAt;
    private Long lastStep;

    protected StaffUser() {}
    public StaffUser(String email, String name, String hash, boolean temporary) {
        this.email=normalize(email);
        this.displayName=name==null?"":name.strip();
        if (this.email.length()>254 || !this.email.matches("[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}")
            || displayName.isEmpty() || displayName.length()>100 || displayName.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid account");
        password(hash,temporary);
    }

    public static String normalize(String value) { return value==null?"":value.strip().toLowerCase(Locale.ROOT); }
    public UUID id() { return id; }
    public String name() { return displayName; }
    public boolean active() { return active; }
    public void active(boolean enabled) { active=enabled; }
    public boolean enrolled() { return enrolledAt!=null || emailVerified(); }
    boolean emailVerified() { return emailVerifiedAt!=null; }
    String email() { return email; }
    void verifyEmail() {
        clearMfa();
        emailVerifiedAt=Instant.now();
    }
    public void password(String hash,boolean temporary) {
        passwordHash=hash;
        mustChange=temporary;
        passwordChangedAt=Instant.now();
    }
    public void clearMfa() {
        sealedSeed=null;
        enrollmentStarted=null;
        enrolledAt=null;
        emailVerifiedAt=null;
        lastStep=null;
    }

    String hash() { return passwordHash; }
    boolean temporary() { return mustChange; }
    byte[] seed() { return sealedSeed; }
    Long lastStep() { return lastStep; }
    boolean pending() { return enrollmentStarted!=null && enrollmentStarted.isAfter(Instant.now().minusSeconds(600)); }
    void begin(byte[] sealed) {
        sealedSeed=sealed;
        enrollmentStarted=Instant.now();
    }
    void verified(long step) {
        lastStep=step;
        enrollmentStarted=null;
        if (!enrolled()) enrolledAt=Instant.now();
    }
    void signedIn() { lastLogin=Instant.now(); }
}
