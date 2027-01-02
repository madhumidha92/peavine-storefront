package com.peavine.site.authentication;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class Passwords {
    private final PasswordEncoder encoder;
    private final String dummy;

    public Passwords(PasswordEncoder encoder) {
        this.encoder=encoder;
        dummy=encoder.encode(Factors.token());
    }

    public boolean matches(StaffUser user,String raw) {
        return raw!=null && raw.length()<=256 && encoder.matches(raw,user==null?dummy:user.hash())
            && user!=null && user.active();
    }

    public String hash(String password) {
        if (password==null || password.isBlank() || password.length()<15 || password.length()>256)
            throw new IllegalArgumentException("Password length");
        return encoder.encode(password);
    }
}
