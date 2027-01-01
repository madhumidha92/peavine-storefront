package com.peavine.site.authentication;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class Attempts {
    private final JdbcTemplate db;
    public Attempts(JdbcTemplate db) { this.db=db; }

    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public boolean allow(String identity) {
        db.update("delete from storefront.admin_attempts where since<now()-interval '1 hour'");
        return increment("global")<=120 && increment("identity:"+identity)<=8;
    }

    private int increment(String bucket) {
        return db.queryForObject("""
            insert into storefront.admin_attempts as a(bucket,since,hits) values(?,now(),1)
            on conflict(bucket) do update set
              hits=case when a.since<=now()-interval '10 minutes' then 1 else a.hits+1 end,
              since=case when a.since<=now()-interval '10 minutes' then now() else a.since end
            returning hits
            """,Integer.class,Factors.digest(bucket));
    }

    public void clear(String identity) {
        db.update("delete from storefront.admin_attempts where bucket=?",Factors.digest("identity:"+identity));
    }
}
