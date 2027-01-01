package com.peavine.site.authentication;

import com.peavine.site.audit.Audit;
import static com.peavine.site.audit.Audit.Event.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/api")
public class StaffLogin {
    private final StaffRepository users;
    private final Passwords passwords;
    private final Factors factors;
    private final Sessions sessions;
    private final Attempts attempts;
    private final Audit audit;
    private final JdbcTemplate db;

    public StaffLogin(StaffRepository users, Passwords passwords, Factors factors, Sessions sessions,
                      Attempts attempts, Audit audit, JdbcTemplate db) {
        this.users=users;
        this.passwords=passwords;
        this.factors=factors;
        this.sessions=sessions;
        this.attempts=attempts;
        this.audit=audit;
        this.db=db;
    }

    @GetMapping("/csrf")
    Map<String,String> csrf(CsrfToken token) { return Map.of("csrf",token.getToken()); }

    public record Credentials(String email,String password,String code,String replacement) {
        @Override public String toString() { return "[private]"; }
    }

    private ResponseEntity<?> failure(StaffUser user,int status) {
        UUID id=user==null?null:user.id();
        audit.account(id,status==429?LOGIN_LIMIT:LOGIN,id,false);
        return ResponseEntity.status(status).body(Map.of("error","Unable to sign in."));
    }

    @PostMapping(value="/login",consumes="application/json")
    @Transactional
    public ResponseEntity<?> login(@RequestBody Credentials c,HttpServletRequest request) {
        String email=StaffUser.normalize(c.email());
        if (!factors.configured()) return ResponseEntity.status(503).build();
        if (!attempts.allow(email)) return failure(null,429);
        StaffUser user=users.findByEmail(email).orElse(null);
        if (!passwords.matches(user,c.password())) return failure(user,401);
        UUID id=user.id();
        if (!db.queryForObject("""
            select exists(select from storefront.admin_store_roles r join storefront.stores s on r.store_id=s.id
            where r.user_id=? and r.enabled and s.active)
            """,Boolean.class,id)) return failure(user,401);

        boolean enroll=!user.enrolled();
        if (c.code()==null || c.code().isBlank()) {
            if (enroll) return ResponseEntity.ok(Map.of("step","setup","key",factors.start(user),"change",user.temporary()));
            return ResponseEntity.ok(Map.of("step","verify","change",user.temporary()));
        }

        if (user.temporary() && (c.replacement()==null || c.replacement().isBlank() ||
            c.replacement().length()<15 || c.replacement().length()>256 || c.password().equals(c.replacement())))
            return failure(user,401);

        if (!factors.accept(user,c.code())) {
            if (enroll || !c.code().matches("[0-9a-f]{32}") ||
                db.update("delete from storefront.admin_recovery_codes where user_id=? and digest=?",
                    id,Factors.digest(c.code()))!=1) return failure(user,401);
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
        user.signedIn();
        attempts.clear(email);
        sessions.forget(request);
        audit.account(id,LOGIN,id,true);
        return ResponseEntity.ok().header("Set-Cookie",sessions.issue(id),sessions.clearCsrf()).body(Map.of("step","done","codes",codes));
    }

    @GetMapping("/me")
    @Transactional(readOnly=true)
    public Map<String,Object> me(@RequestAttribute UUID staff) {
        return Map.of("id",staff,"name",users.findById(staff).orElseThrow().name(),
            "stores",db.queryForList("""
                select s.id,s.store_code,s.name,r.role from storefront.admin_store_roles r
                join storefront.stores s on s.id=r.store_id where r.user_id=? and r.enabled and s.active
                order by s.store_code
                """,staff));
    }

    @PostMapping("/logout")
    @Transactional
    public ResponseEntity<?> logout(@RequestAttribute UUID staff,HttpServletRequest request) {
        sessions.forget(request);
        audit.account(staff,LOGOUT,staff,true);
        return ResponseEntity.noContent().header("Set-Cookie",sessions.cookie(""),sessions.clearCsrf()).build();
    }
}
