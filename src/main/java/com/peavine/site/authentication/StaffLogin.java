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
    private final SignInService auth;
    private final Factors factors;
    private final Sessions sessions;
    private final Attempts attempts;
    private final Audit audit;
    private final JdbcTemplate db;

    public StaffLogin(StaffRepository users, SignInService auth, Factors factors, Sessions sessions,
                      Attempts attempts, Audit audit, JdbcTemplate db) {
        this.users=users;
        this.auth=auth;
        this.factors=factors;
        this.sessions=sessions;
        this.attempts=attempts;
        this.audit=audit;
        this.db=db;
    }

    @GetMapping("/csrf")
    Map<String,String> csrf(CsrfToken token) { return Map.of("csrf",token.getToken()); }

    public record Credentials(String email,String password,String code,String replacement,boolean recovery) {
        @Override public String toString() { return "[private]"; }
    }

    @PostMapping(value="/login",consumes="application/json")
    public ResponseEntity<?> login(@RequestBody Credentials c,HttpServletRequest request) {
        if (!factors.configured()) return ResponseEntity.status(503).build();
        // Rate-limit before acquiring a connection for the sign-in transaction.
        if (!attempts.allow(StaffUser.normalize(c.email()))) {
            audit.account(null,LOGIN_LIMIT,null,false);
            return ResponseEntity.status(429).body(Map.of("error","Unable to sign in."));
        }
        return auth.login(c,request);
    }

    @GetMapping("/me")
    @Transactional(readOnly=true)
    public Map<String,Object> me(@RequestAttribute UUID staff) {
        var user=users.findById(staff).orElseThrow();
        return Map.of("id",staff,"name",user.name(),"emailVerified",user.emailVerified(),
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
