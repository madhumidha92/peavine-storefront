package com.peavine.site.authentication;

import com.peavine.site.audit.Audit;
import static com.peavine.site.audit.Audit.Event.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.peavine.site.authentication.StaffLogin.Credentials;

@Service
public class SignInService {
    private final StaffRepository users;
    private final Passwords passwords;
    private final Factors factors;
    private final Sessions sessions;
    private final EmailCodes emailCodes;
    private final Attempts attempts;
    private final Audit audit;
    private final JdbcTemplate db;

    public SignInService(StaffRepository users, Passwords passwords, Factors factors, Sessions sessions,
                      Attempts attempts, Audit audit, JdbcTemplate db, EmailCodes emailCodes) {
        this.emailCodes=emailCodes;
        this.users=users;
        this.passwords=passwords;
        this.factors=factors;
        this.sessions=sessions;
        this.attempts=attempts;
        this.audit=audit;
        this.db=db;
    }

    private ResponseEntity<?> failure(StaffUser user) {
        UUID id=user==null?null:user.id();
        audit.account(null,LOGIN,id,false);
        return ResponseEntity.status(401).body(Map.of("error","Unable to sign in."));
    }

    @Transactional
    public ResponseEntity<?> login(Credentials c,HttpServletRequest request) {
        String email=StaffUser.normalize(c.email());
        StaffUser user=users.findByEmail(email).orElse(null);
        if (!passwords.matches(user,c.password())) return failure(user);
        UUID id=user.id();
        if (!db.queryForObject("""
            select exists(select from storefront.admin_store_roles r join storefront.stores s on r.store_id=s.id
            where r.user_id=? and r.enabled and s.active)
            """,Boolean.class,id)) return failure(user);

        boolean enroll=!user.enrolled();
        boolean byEmail=emailCodes.applies(user);
        if (c.code()==null || c.code().isBlank()) {
            if (c.recovery()) {
                if (enroll) return failure(user);
                return ResponseEntity.ok(Map.of("step","recovery","change",user.temporary()));
            }
            if (byEmail) return emailCodes.issue(user);
            if (enroll) return ResponseEntity.ok(Map.of("step","setup","key",factors.start(user),"change",user.temporary()));
            return ResponseEntity.ok(Map.of("step","verify","change",user.temporary()));
        }

        if (user.temporary() && (c.replacement()==null || c.replacement().isBlank() ||
            c.replacement().length()<15 || c.replacement().length()>256 || c.password().equals(c.replacement())))
            return failure(user);

        boolean accepted=byEmail ? emailCodes.accept(user,c.code(),request) : factors.accept(user,c.code());
        if (!accepted) {
            if (enroll || !c.code().matches("[0-9a-f]{32}") ||
                db.update("delete from storefront.admin_recovery_codes where user_id=? and digest=?",
                    id,Factors.digest(c.code()))!=1) return failure(user);
            audit.account(id,RECOVERY_USED,id,true);
        }
        if (user.temporary()) {
            user.password(passwords.hash(c.replacement()),false);
            sessions.revoke(id);
            audit.account(id,PASSWORD_CHANGED,id,true);
        }
        var codes=new ArrayList<String>();
        if (enroll) {
            for (int i=0;i<8;i++) {
                var code=Factors.recovery();
                db.update("insert into storefront.admin_recovery_codes(user_id,digest) values(?,?)",id,Factors.digest(code));
                codes.add(code);
            }
            audit.account(id,MFA_ENROLL,id,true);
        }
        db.update("delete from storefront.admin_email_challenges where user_id=?",id);
        user.signedIn();
        attempts.clear(email);
        sessions.forget(request);
        audit.account(id,LOGIN,id,true);
        return ResponseEntity.ok().header("Set-Cookie",sessions.issue(id),sessions.clearCsrf(),emailCodes.clearCookie()).body(Map.of("step","done","codes",codes));
    }
}
