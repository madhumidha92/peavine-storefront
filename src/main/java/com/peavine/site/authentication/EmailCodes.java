package com.peavine.site.authentication;

import com.peavine.site.audit.Audit;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation=Propagation.MANDATORY)
class EmailCodes {
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final String COOKIE="PV_EMAIL";
    private final StaffMail mail;
    private final JdbcTemplate db;
    private final Sessions sessions;
    private final Audit audit;

    EmailCodes(StaffMail mail,JdbcTemplate db,Sessions sessions,Audit audit) {
        this.mail=mail;
        this.db=db;
        this.sessions=sessions;
        this.audit=audit;
    }

    boolean applies(StaffUser user) {
        return user.emailVerified() || (!user.enrolled() && mail.enabled());
    }

    private String cookie(String value) {
        return ResponseCookie.from(COOKIE,value).path("/admin").httpOnly(true).sameSite("Strict")
            .secure(sessions.secure).maxAge(value.isEmpty()?0:300).build().toString();
    }

    String clearCookie() { return cookie(""); }

    // The digest requires both the emailed digits and a random 256-bit secret held only by the browser.
    private byte[] digest(UUID id,String secret,String code) {
        return Factors.digest(id+":"+secret+":"+code);
    }

    // SignInService holds the account row lock through delivery, verification and session issuance.
    ResponseEntity<?> issue(StaffUser user) {
        UUID id=user.id();
        if (!user.enrolled()) user.clearMfa();
        db.update("delete from storefront.admin_email_challenges where expires_at<=clock_timestamp()");
        if (db.queryForObject("""
                select exists(select from storefront.admin_email_challenges
                    where user_id=? and sent_at>clock_timestamp()-interval '60 seconds')
                """,Boolean.class,id)) {
            return ResponseEntity.status(429).header("Retry-After","60").build();
        }

        String secret=Factors.token();
        String code=String.format(Locale.ROOT,"%06d",RANDOM.nextInt(1_000_000));
        try {
            mail.sendCode(user.email(),code);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return unavailable(id);
        } catch (IOException | IllegalArgumentException ex) {
            return unavailable(id);
        }
        db.update("""
            insert into storefront.admin_email_challenges(user_id,digest) values(?,?)
            on conflict(user_id) do update set digest=excluded.digest,sent_at=excluded.sent_at,
                expires_at=excluded.expires_at,failures=0
            """,id,digest(id,secret,code));
        audit.account(null,Audit.Event.EMAIL_CODE_SENT,id,true);
        return ResponseEntity.ok().header("Set-Cookie",cookie(secret))
            .body(Map.of("step","email","change",user.temporary(),"enroll",!user.enrolled()));
    }

    private ResponseEntity<?> unavailable(UUID id) {
        audit.account(null,Audit.Event.EMAIL_CODE_SENT,id,false);
        return ResponseEntity.status(502).build();
    }

    boolean accept(StaffUser user,String code,HttpServletRequest request) {
        if (request.getCookies()==null || !code.matches("[0-9]{6}")) return false;
        String secret=null;
        for (var cookie:request.getCookies()) {
            if (COOKIE.equals(cookie.getName())) secret=cookie.getValue();
        }
        if (secret==null || !secret.matches("[a-zA-Z0-9_-]{43}")) return false;
        var rows=db.queryForList("""
            select digest from storefront.admin_email_challenges
            where user_id=? and failures<5 and expires_at>clock_timestamp() for update
            """,byte[].class,user.id());
        if (rows.isEmpty()) return false;
        if (!MessageDigest.isEqual(rows.getFirst(),digest(user.id(),secret,code))) {
            db.update("update storefront.admin_email_challenges set failures=failures+1 where user_id=?",user.id());
            return false;
        }
        if (!user.emailVerified()) {
            user.verifyEmail();
            audit.account(user.id(),Audit.Event.EMAIL_VERIFIED,user.id(),true);
        }
        return true;
    }
}
