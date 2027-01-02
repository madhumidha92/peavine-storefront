package com.peavine.site.authentication;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class Sessions {
    static final String COOKIE="PV_STAFF";
    private final JdbcTemplate db;
    private final int idle,lifetime;
    final boolean secure;

    public Sessions(JdbcTemplate db,@Value("${staff.idle-minutes}") int idle,
                    @Value("${staff.lifetime-minutes}") int lifetime,
                    @Value("${peavine.public-origin}") String origin, Environment env) {
        this.db=db;
        this.idle=idle;
        this.lifetime=lifetime;
        secure=origin.startsWith("https://");
        if (env.matchesProfiles("production") && !secure) throw new IllegalStateException("HTTPS required");
        if (idle<1 || lifetime<idle || lifetime>1440) throw new IllegalStateException("Invalid staff session limits");
    }

    String cookie(String value) {
        var builder=ResponseCookie.from(COOKIE,value).httpOnly(true).secure(secure).sameSite("Strict").path("/admin");
        if (value.isEmpty()) builder.maxAge(0);
        return builder.build().toString();
    }

    String clearCsrf() {
        return ResponseCookie.from("PV_CSRF","").httpOnly(true).secure(secure)
            .sameSite("Strict").path("/admin").maxAge(0).build().toString();
    }

    String issue(UUID id) {
        db.update("delete from storefront.admin_sessions where expires_at<=now()");
        String value=Factors.token();
        db.update("""
            insert into storefront.admin_sessions(digest,user_id,expires_at)
            values(?,?,now()+?*interval '1 minute')
            """,Factors.digest(value),id,lifetime);
        return cookie(value);
    }

    private byte[] digest(HttpServletRequest request) {
        if (request.getCookies()!=null) for (var c:request.getCookies())
            if (COOKIE.equals(c.getName()) && c.getValue().matches("[A-Za-z0-9_-]{43}"))
                return Factors.digest(c.getValue());
        return null;
    }

    UUID authenticate(HttpServletRequest request) {
        byte[] hash=digest(request);
        if (hash==null) return null;
        var ids=db.queryForList("""
            update storefront.admin_sessions s set touched_at=now()
            from storefront.admin_users u
            where s.digest=? and s.user_id=u.id and u.active and (u.enrolled_at is not null or u.email_verified_at is not null)
              and not u.must_change and s.expires_at>now()
              and s.touched_at>now()-?*interval '1 minute'
            returning u.id
            """,UUID.class,hash,idle);
        return ids.isEmpty()?null:ids.getFirst();
    }

    public boolean current(HttpServletRequest request,UUID actor) {
        return db.queryForObject("select exists(select from storefront.admin_sessions where user_id=? and digest=? and expires_at>now())",
            Boolean.class,actor,digest(request));
    }

    void forget(HttpServletRequest request) {
        byte[] hash=digest(request);
        if (hash!=null) db.update("delete from storefront.admin_sessions where digest=?",hash);
    }
    public void revoke(UUID id) {
        db.update("delete from storefront.admin_sessions where user_id=?",id);
        db.update("delete from storefront.admin_email_challenges where user_id=?",id);
    }
}
