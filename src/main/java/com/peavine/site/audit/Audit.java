package com.peavine.site.audit;

import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class Audit {
    private final JdbcTemplate db;
    public Audit(JdbcTemplate db) { this.db = db; }

    public enum Event {
        BOOTSTRAP, LOGIN, LOGIN_LIMIT, LOGOUT, SESSION_REVOKED, MFA_ENROLL, MFA_RESET,
        EMAIL_CODE_SENT, EMAIL_VERIFIED, RECOVERY_USED, CREATED, ACTIVATED, DISABLED, ROLE_ASSIGNED, ROLE_REVOKED,
        PASSWORD_CHANGED, PASSWORD_RESET, ACCESS_DENIED, REAUTH_FAILED, CONFIG_CHANGED,
        PRODUCT_EDITED, LISTING_HIDDEN, LISTING_PUBLISHED
    }

    // Only identifiers and server-defined status or role labels cross this boundary.
    public void write(UUID actor, UUID store, Event event, UUID target, boolean ok, String before, String after) {
        String entity=switch (event) {
            case PRODUCT_EDITED, LISTING_HIDDEN, LISTING_PUBLISHED -> "PRODUCT";
            default -> "ADMIN_USER";
        };
        String correlation = MDC.get("request_id");
        db.update("""
            insert into storefront.audit_logs(actor_id,store_id,action,entity_type,entity_id,
                correlation_id,success,previous_value,updated_value) values(?,?,?,?,?,?,?,?,?)
            """,actor,store,event.name(),entity,target,correlation==null?UUID.randomUUID().toString():correlation,
            ok,before,after);
    }

    public void account(UUID actor, Event event, UUID subject, boolean ok) {
        var stores=db.queryForList("select store_id from storefront.admin_store_roles where user_id=? and enabled",
            UUID.class,subject);
        if (stores.isEmpty()) write(actor,null,event,subject,ok,null,null);
        for (UUID store:stores) write(actor,store,event,subject,ok,null,null);
    }

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void denied(UUID actor, UUID store) {
        if (actor!=null && store==null) account(actor,Event.ACCESS_DENIED,actor,false);
        else write(actor,store,Event.ACCESS_DENIED,actor,false,null,null);
    }
}
