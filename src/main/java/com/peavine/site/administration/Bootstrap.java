package com.peavine.site.administration;

import com.peavine.site.audit.Audit;
import com.peavine.site.authentication.*;
import java.util.*;
import java.io.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class Bootstrap {
    private final JdbcTemplate db;
    private final StaffRepository users;
    private final Passwords passwords;
    private final Factors factors;
    private final Audit audit;

    public Bootstrap(JdbcTemplate db,StaffRepository users,Passwords passwords,Factors factors,Audit audit) {
        this.db=db;
        this.users=users;
        this.passwords=passwords;
        this.factors=factors;
        this.audit=audit;
    }

    public static void prompt(Bootstrap service) throws IOException {
        var console=System.console();
        String email,name;
        char[] password;
        if (console!=null) {
            email=console.readLine("Owner email: ");
            name=console.readLine("Display name: ");
            password=console.readPassword("New password (15–256 characters): ");
            char[] confirm=console.readPassword("Confirm password: ");
            boolean same=Arrays.equals(password,confirm);
            Arrays.fill(confirm,'\0');
            if (!same) {
                Arrays.fill(password,'\0');
                throw new IllegalArgumentException("Passwords differ");
            }
        } else {
            // Private stdin for the isolated automation runner. No credential arguments.
            var reader=new BufferedReader(new InputStreamReader(System.in,java.nio.charset.StandardCharsets.UTF_8));
            email=reader.readLine();
            name=reader.readLine();
            password=Objects.requireNonNull(reader.readLine()).toCharArray();
        }
        try { service.initialize(email,name,new String(password)); }
        finally { Arrays.fill(password,'\0'); }
        System.out.println("Owner created. Complete authenticator setup at /admin/login.");
    }

    @Transactional
    public void initialize(String email,String name,String password) {
        if (!factors.configured()) throw new IllegalStateException("Configure ADMIN_MFA_KEY first");
        db.execute("lock table storefront.admin_users in share row exclusive mode");
        if (users.count()!=0 || db.queryForObject(
                "select exists(select from storefront.audit_logs where action='BOOTSTRAP')",Boolean.class))
            throw new IllegalStateException("Already initialized");
        UUID store=db.queryForObject("select id from storefront.stores where store_code='PEAVINE-001' and active",UUID.class);
        var user=users.saveAndFlush(new StaffUser(email,name,passwords.hash(password),false));
        db.update("insert into storefront.admin_store_roles(user_id,store_id,role) values(?,?,'OWNER')",user.id(),store);
        audit.write(null,store,Audit.Event.BOOTSTRAP,user.id(),true,null,"OWNER");
    }
}
