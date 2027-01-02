package com.peavine.site.authorization;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

@Service
public class Access {
    public enum Role { OWNER, MANAGER, EMPLOYEE }

    private final JdbcTemplate db;
    public Access(JdbcTemplate db) { this.db=db; }

    public Role require(UUID actor,UUID store,Role... allowed) {
        var roles=db.queryForList("""
            select r.role from storefront.admin_store_roles r
            join storefront.admin_users u on u.id=r.user_id and u.active
            join storefront.stores s on s.id=r.store_id and s.active
            where r.user_id=? and r.store_id=? and r.enabled
            """,String.class,actor,store);
        if (!roles.isEmpty()) {
            Role role=Role.valueOf(roles.getFirst());
            if (allowed.length==0 || Arrays.asList(allowed).contains(role)) return role;
        }
        throw new AccessDeniedException("Store access denied");
    }

    // Identity-wide operations require ownership everywhere the target has a grant.
    public void covers(UUID actor,UUID target) {
        if (db.queryForObject("""
            select exists(select from storefront.admin_store_roles t
                where t.user_id=? and t.enabled and not exists(
                    select from storefront.admin_store_roles a join storefront.stores s on s.id=a.store_id
                    where a.user_id=? and a.store_id=t.store_id and s.active and a.enabled and a.role='OWNER'))
            """,Boolean.class,target,actor)) throw new AccessDeniedException("Insufficient scope");
    }
}
