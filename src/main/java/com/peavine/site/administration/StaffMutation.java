package com.peavine.site.administration;

import com.peavine.site.audit.Audit;
import com.peavine.site.authentication.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Called inside the account or catalog transaction, before any write to the subject. */
@Component
class StaffMutation {
    private final JdbcTemplate db;
    private final Sessions sessions;
    private final StaffRepository users;
    private final Passwords passwords;
    private final Attempts attempts;
    private final Audit audit;

    StaffMutation(JdbcTemplate db, Sessions sessions, StaffRepository users, Passwords passwords,
                  Attempts attempts, Audit audit) {
        this.db=db;
        this.sessions=sessions;
        this.users=users;
        this.passwords=passwords;
        this.attempts=attempts;
        this.audit=audit;
    }

    static class IncorrectPassword extends AccessDeniedException {
        IncorrectPassword() { super("Reauthentication required"); }
    }

    void begin(HttpServletRequest request, UUID actor) {
        // Serialize with role changes and session revocations across replicas.
        db.execute("select pg_advisory_xact_lock(79131001)");
        if (!sessions.current(request,actor)) throw new AccessDeniedException("Expired");
    }

    void confirm(UUID actor, UUID store, String confirmation) {
        String bucket="reauth:"+actor;
        if (!attempts.allow(bucket)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        var acting=users.lock(actor).orElseThrow();
        if (!passwords.matches(acting,confirmation)) {
            audit.write(actor,store,Audit.Event.REAUTH_FAILED,actor,false,null,null);
            throw new IncorrectPassword();
        }
        attempts.clear(bucket);
    }
}
