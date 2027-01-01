package com.peavine.site.administration;

import com.peavine.site.audit.Audit;
import com.peavine.site.authentication.*;
import com.peavine.site.authorization.Access;
import com.peavine.site.authorization.Access.Role;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static com.peavine.site.audit.Audit.Event.*;

@Service
public class AccountService {
    public enum Action { CREATE, DISABLE, ACTIVATE, ASSIGN, REMOVE, RESET_PASSWORD, PASSWORD, RESET_MFA, REVOKE }
    public record Change(UUID store,Action action,UUID target,UUID destination,Role role,String email,
                         String name,String password,String confirmation) {
        @Override public String toString() { return "[private]"; }
    }

    private final Access access;
    private final StaffRepository users;
    private final Sessions sessions;
    private final Passwords passwords;
    private final Attempts attempts;
    private final Audit audit;
    private final JdbcTemplate db;

    public AccountService(Access access,StaffRepository users,Sessions sessions,Passwords passwords,
                          Attempts attempts,Audit audit,JdbcTemplate db) {
        this.access=access;
        this.users=users;
        this.sessions=sessions;
        this.passwords=passwords;
        this.attempts=attempts;
        this.audit=audit;
        this.db=db;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> list(UUID actor,UUID store) {
        access.require(actor,store,Role.OWNER);
        return db.queryForList("""
            select u.id,u.email,u.display_name,u.active,u.last_login,u.must_change,
                u.enrolled_at is not null as enrolled,r.role,r.enabled
            from storefront.admin_users u join storefront.admin_store_roles r on r.user_id=u.id
            where r.store_id=? order by u.display_name,u.id
            """,store);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(UUID actor,UUID store) {
        var role=access.require(actor,store,Role.OWNER,Role.MANAGER);
        return db.queryForList("""
            select occurred_at,actor_id,action,entity_type,entity_id,previous_value,updated_value,success,correlation_id
            from storefront.audit_logs where (store_id=? or (store_id is null and actor_id is null and ?))
            and (? or entity_type in ('PRODUCT','INVENTORY','PICKUP'))
            order by occurred_at desc,id limit 100
            """,store,role==Role.OWNER,role==Role.OWNER);
    }

    private static class IncorrectPassword extends AccessDeniedException {
        IncorrectPassword() { super("Reauthentication required"); }
    }

    // Serialize rare staff mutations across all replicas. Recheck authorization after waiting.
    @Transactional(noRollbackFor=IncorrectPassword.class)
    public void change(UUID actor,Change c,HttpServletRequest request) {
        if (c.action()==null) throw new IllegalArgumentException();
        db.execute("select pg_advisory_xact_lock(79131001)");
        if (!sessions.current(request,actor)) throw new AccessDeniedException("Expired");
        boolean self=c.action()==Action.PASSWORD;
        if (self) access.require(actor,c.store());
        else access.require(actor,c.store(),Role.OWNER);

        String bucket="reauth:"+actor;
        if (!attempts.allow(bucket)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        var acting=users.lock(actor).orElseThrow();
        if (!passwords.matches(acting,c.confirmation())) {
            audit.write(actor,c.store(),REAUTH_FAILED,actor,false,null,null);
            throw new IncorrectPassword();
        }
        attempts.clear(bucket);
        if (c.action()==Action.CREATE) {
            if (c.role()==null || users.findByEmail(StaffUser.normalize(c.email())).isPresent())
                throw new IllegalArgumentException();
            var created=users.saveAndFlush(new StaffUser(c.email(),c.name(),passwords.hash(c.password()),true));
            audit.write(actor,c.store(),CREATED,created.id(),true,null,null);
            assign(actor,created.id(),c.store(),c.role());
            return;
        }
        UUID target=self?actor:c.target();
        if (target==null || !db.queryForObject("""
            select exists(select from storefront.admin_store_roles where store_id=? and user_id=?)
            """,Boolean.class,c.store(),target)) throw new AccessDeniedException("Unknown account");
        if (!self) access.covers(actor,target);
        var user=users.lock(target).orElseThrow();
        switch (c.action()) {
            case ASSIGN -> {
                UUID store=c.destination()==null?c.store():c.destination();
                access.require(actor,store,Role.OWNER);
                if (c.role()==null) throw new IllegalArgumentException();
                if (c.role()!=Role.OWNER) protect(target,store);
                assign(actor,target,store,c.role());
            }
            case REMOVE -> {
                protect(target,c.store());
                String previous=role(target,c.store());
                if (previous==null) throw new IllegalArgumentException();
                db.update("update storefront.admin_store_roles set enabled=false where user_id=? and store_id=?",
                    target,c.store());
                audit.write(actor,c.store(),ROLE_REVOKED,target,true,previous,null);
            }
            case ACTIVATE,DISABLE -> {
                boolean enabled=c.action()==Action.ACTIVATE;
                if (!enabled) protect(target,null);
                user.active(enabled);
                audit.account(actor,enabled?ACTIVATED:DISABLED,target,true);
            }
            case PASSWORD,RESET_PASSWORD -> {
                if (!self && actor.equals(target)) throw new IllegalArgumentException();
                if (!self) protect(target,null);
                if (passwords.matches(user,c.password())) throw new IllegalArgumentException();
                user.password(passwords.hash(c.password()),!self);
                if (!user.enrolled()) user.clearMfa();
                audit.account(actor,self?PASSWORD_CHANGED:PASSWORD_RESET,target,true);
            }
            case RESET_MFA -> {
                if (actor.equals(target)) throw new IllegalArgumentException();
                protect(target,null);
                user.clearMfa();
                db.update("delete from storefront.admin_recovery_codes where user_id=?",target);
                audit.account(actor,MFA_RESET,target,true);
            }
            case REVOKE -> { }
            default -> throw new IllegalArgumentException();
        }
        sessions.revoke(target);
        audit.write(actor,c.store(),SESSION_REVOKED,target,true,null,null);
    }

    private String role(UUID user,UUID store) {
        return db.queryForList("""
            select role from storefront.admin_store_roles where user_id=? and store_id=? and enabled
            """,String.class,user,store).stream().findFirst().orElse(null);
    }

    private void assign(UUID actor,UUID target,UUID store,Role role) {
        String before=role(target,store);
        db.update("""
            insert into storefront.admin_store_roles(user_id,store_id,role) values(?,?,?)
            on conflict(user_id,store_id) do update set role=excluded.role,enabled=true
            """,target,store,role.name());
        audit.write(actor,store,ROLE_ASSIGNED,target,true,before,role.name());
    }

    private void protect(UUID target,UUID store) {
        boolean last=db.queryForObject("""
            select exists(select from storefront.admin_store_roles r join storefront.admin_users u on u.id=r.user_id
              where r.user_id=? and r.enabled and r.role='OWNER' and u.active
              and (cast(? as uuid) is null or r.store_id=?)
              and not exists(select from storefront.admin_store_roles other
                  join storefront.admin_users a on a.id=other.user_id
                  where other.store_id=r.store_id and other.role='OWNER' and other.enabled
                    and a.active and a.enrolled_at is not null and not a.must_change and a.id<>r.user_id))
            """,Boolean.class,target,store,store);
        if (last) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
}
