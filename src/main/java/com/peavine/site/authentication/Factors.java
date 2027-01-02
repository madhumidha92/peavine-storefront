package com.peavine.site.authentication;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.bouncycastle.util.encoders.Base32;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class Factors {
    private static final SecureRandom RANDOM=new SecureRandom();
    private final SecretKey key;
    private final TimeBasedOneTimePasswordGenerator generator=new TimeBasedOneTimePasswordGenerator();

    public Factors(@Value("${staff.key}") String configured, Environment env) {
        byte[] bytes=Base64.getDecoder().decode(configured);
        if (bytes.length==0 && !env.matchesProfiles("production")) {
            key=null; // Local storefront-only mode. No enrollment or login.
        } else {
            if (bytes.length!=32) throw new IllegalStateException("Supply a 32-byte ADMIN_MFA_KEY");
            key=new SecretKeySpec(bytes,"AES");
        }
    }

    public boolean configured() { return key!=null; }
    private static byte[] random(int length) {
        byte[] value=new byte[length];
        RANDOM.nextBytes(value);
        return value;
    }
    public static String token() { return Base64.getUrlEncoder().withoutPadding().encodeToString(random(32)); }
    public static byte[] digest(String value) {
        try { return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
    static String recovery() { return HexFormat.of().formatHex(random(16)); }

    // Bind each authenticated ciphertext to its account. Layout is nonce || ciphertext || tag.
    private byte[] crypt(UUID account, byte[] input, int mode) {
        try {
            var cipher=Cipher.getInstance("AES/GCM/NoPadding");
            boolean seal=mode==Cipher.ENCRYPT_MODE;
            byte[] nonce=seal?random(12):Arrays.copyOf(input,12);
            cipher.init(mode,key,new GCMParameterSpec(128,nonce));
            cipher.updateAAD(account.toString().getBytes(StandardCharsets.UTF_8));
            if (!seal) return cipher.doFinal(input,12,input.length-12);
            byte[] body=cipher.doFinal(input);
            return java.nio.ByteBuffer.allocate(12+body.length).put(nonce).put(body).array();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("MFA key unavailable");
        }
    }
    String start(StaffUser user) {
        byte[] seed=random(20);
        user.begin(crypt(user.id(),seed,Cipher.ENCRYPT_MODE));
        return Base32.toBase32String(seed);
    }
    boolean accept(StaffUser user,String code) {
        if (code==null || !code.matches("[0-9]{6}") || (!user.enrolled() && !user.pending())) return false;
        var secret=new SecretKeySpec(crypt(user.id(),user.seed(),Cipher.DECRYPT_MODE),generator.getAlgorithm());
        long step=Instant.now().getEpochSecond()/30;
        try {
            for (long candidate=step-1; candidate<=step+1; candidate++) {
                if (user.lastStep()!=null && candidate<=user.lastStep()) continue;
                if (generator.validateOneTimePassword(secret,Instant.ofEpochSecond(candidate*30),code)) {
                    user.verified(candidate);
                    return true;
                }
            }
            return false;
        } catch (InvalidKeyException ex) { throw new IllegalStateException("Invalid enrollment"); }
    }
}
