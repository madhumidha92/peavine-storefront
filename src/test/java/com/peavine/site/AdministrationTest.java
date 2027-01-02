package com.peavine.site;

import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import com.fasterxml.jackson.databind.*;
import com.peavine.site.administration.Bootstrap;
import com.peavine.site.authentication.Factors;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.util.encoders.Base32;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties="peavine.public-origin=https://staff.example.test")
@AutoConfigureMockMvc(print=MockMvcPrint.NONE)
@Testcontainers
class AdministrationTest {
    @Container
    static final PostgreSQLContainer<?> PG=new PostgreSQLContainer<>("postgres:17-alpine")
        .withTmpFs(Map.of("/var/lib/postgresql/data","rw,size=256m"));

    private static final String ORIGIN="https://staff.example.test";
    private static final String KEY=Base64.getEncoder().encodeToString(Factors.digest(Factors.token()));
    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry config) {
        config.add("spring.datasource.url",PG::getJdbcUrl);
        config.add("spring.datasource.username",PG::getUsername);
        config.add("spring.datasource.password",PG::getPassword);
        config.add("staff.key",()->KEY);
    }

    @Autowired MockMvc mvc;
    @Autowired Bootstrap bootstrap;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper mapper;
    private static UUID store;
    private static Person owner;

    private static class Person {
        String email=UUID.randomUUID()+"@example.test";
        String password=Factors.token();
        String seed;
        JsonNode codes;
        UUID id;
        Cookie session;
    }

    @BeforeEach
    void initialize() throws Exception {
        if (owner!=null) return;
        store=db.queryForObject("select id from storefront.stores where store_code='PEAVINE-001'",UUID.class);
        owner=new Person();
        bootstrap.initialize("  "+owner.email.toUpperCase(Locale.ROOT)+"  ","Test Owner",owner.password);
        enroll(owner,false);
    }

    private int status(Cookie cookie) throws Exception {
        return mvc.perform(get("/admin/api/me").cookie(cookie)).andReturn().getResponse().getStatus();
    }

    private MockHttpServletResponse send(Person actor,String action,Object body,Cookie... extra) throws Exception {
        var init=mvc.perform(get("/admin/api/csrf")).andReturn().getResponse();
        var builder=post("/admin/api/"+action).header("Origin",ORIGIN)
            .header("X-XSRF-TOKEN",json(init).get("csrf").asText()).cookie(init.getCookie("PV_CSRF"))
            .contentType("application/json").content(mapper.writeValueAsBytes(body));
        if (extra.length>0) builder.cookie(extra);
        if (actor!=null && actor.session!=null) builder.cookie(actor.session);
        return mvc.perform(builder).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse response) throws Exception {
        assertEquals(200,response.getStatus());
        return mapper.readTree(response.getContentAsByteArray());
    }

    private MockHttpServletResponse login(Person p,String code,String replacement,Cookie... extra) throws Exception {
        return send(null,"login",Map.of("email",p.email,"password",p.password,"code",code,"replacement",replacement),extra);
    }

    private Cookie issued(MockHttpServletResponse response) {
        assertEquals(200,response.getStatus());
        Cookie cookie=response.getCookie("PV_STAFF");
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly() && cookie.getSecure());
        assertEquals("/admin",cookie.getPath());
        assertEquals("Strict",cookie.getAttribute("SameSite"));
        return cookie;
    }

    private String totp(Person p,Instant instant) throws Exception {
        var generator=new TimeBasedOneTimePasswordGenerator();
        return generator.generateOneTimePasswordString(
            new SecretKeySpec(Base32.decode(p.seed),generator.getAlgorithm()),instant,Locale.ROOT);
    }

    private void enroll(Person p,boolean temporary) throws Exception {
        var begin=login(p,"","");
        assertNull(begin.getCookie("PV_STAFF"));
        var data=json(begin);
        assertEquals(temporary,data.path("change").asBoolean());
        p.seed=data.required("key").asText();
        var replacement=temporary?Factors.token():"";
        var response=login(p,totp(p,Instant.now()),replacement);
        p.codes=json(response).required("codes");
        assertEquals(8,p.codes.size());
        p.session=issued(response);
        if (temporary) p.password=replacement;
        p.id=db.queryForObject("select id from storefront.admin_users where email=?",UUID.class,p.email);
        assertEquals(200,status(p.session));
    }

    private int change(Person actor,Person target,String action,String role,String password) throws Exception {
        return send(actor,"change",Map.of("store",store,"target",target.id,"role",role,
            "action",action,"confirmation",actor.password,"password",password)).getStatus();
    }

    private Person create(String role) throws Exception {
        var p=new Person();
        assertEquals(200,send(owner,"change",Map.of("store",store,"action","CREATE","email",p.email,
            "name","Test Staff","role",role,"password",p.password,"confirmation",owner.password)).getStatus());
        return p;
    }

    @Test void bootstrapAndRedaction() throws Exception {
        assertThrows(IllegalStateException.class,()->bootstrap.initialize(owner.email,"Second",Factors.token()));
        var hash=db.queryForObject("select password_hash from storefront.admin_users where id=?",String.class,owner.id);
        assertTrue(hash.startsWith("$argon2id$"));
        assertFalse(hash.contains(owner.password));
        assertTrue(db.queryForObject("select last_login is not null from storefront.admin_users where id=?",Boolean.class,owner.id));
        String audit=db.queryForObject("select json_agg(a)::text from storefront.audit_logs a",String.class);
        assertTrue(audit.contains("BOOTSTRAP") && audit.contains("MFA_ENROLL") && audit.contains("LOGIN"));
        var staff=json(send(owner,"users",Map.of("store",store))).toString();
        for (var secret:List.of(hash,owner.password,owner.seed,owner.codes.get(0).asText(),owner.session.getValue())) {
            assertFalse(audit.contains(secret));
            assertFalse(staff.contains(secret));
        }
        assertFalse(audit.contains(owner.email));
        assertThrows(org.springframework.dao.DataAccessException.class,()->
            db.update("update storefront.audit_logs set success=false where false"));
    }

    @Test void rejectAnonymousMissingCsrfWrongOriginAndRepeatedAttempts() throws Exception {
        assertEquals(401,status(new Cookie("age","yes")));
        assertEquals(401,send(null,"overview",Map.of("store",store)).getStatus());
        for (String action:List.of("login","change","logout","edit")) {
            var response=mvc.perform(post("/admin/api/"+action).header("Origin",ORIGIN)
                .cookie(owner.session).contentType("application/json").content("{}")).andReturn().getResponse();
            assertEquals(403,response.getStatus());
        }
        assertEquals(403,mvc.perform(post("/admin/api/login").header("Origin","https://elsewhere.test"))
            .andReturn().getResponse().getStatus());
        var guest=new Person();
        var first=login(guest,"","");
        assertEquals(401,first.getStatus());
        var wrong=new Person();
        wrong.email=owner.email;
        assertEquals(first.getContentAsString(),login(wrong,"","").getContentAsString());
        for (int i=1;i<8;i++) assertEquals(401,login(guest,"","").getStatus());
        assertEquals(429,login(guest,"","").getStatus());
        assertTrue(db.queryForObject("select exists(select from storefront.audit_logs where action='ACCESS_DENIED' and not success)",Boolean.class));
    }

    @Test void expiredEnrollmentAndReusedAuthenticatorCodesFail() throws Exception {
        var p=create("EMPLOYEE");
        p.seed=json(login(p,"","")).required("key").asText();
        db.update("update storefront.admin_users set enrollment_started=now()-interval '11 minutes' where email=?",p.email);
        String next=Factors.token();
        assertEquals(401,login(p,totp(p,Instant.now()),next).getStatus());
        p.seed=json(login(p,"","")).required("key").asText();
        String code=totp(p,Instant.now());
        issued(login(p,code,next));
        p.password=next;
        assertEquals(401,login(p,code,"").getStatus());
    }

    @Test void authenticatorExpiryReplayRecoveryAndLogout() throws Exception {
        Person clerk=create("EMPLOYEE");
        enroll(clerk,true);
        assertEquals(401,login(clerk,"invalid","").getStatus());
        assertEquals(401,login(clerk,totp(clerk,Instant.now().minusSeconds(180)),"").getStatus());
        String code=clerk.codes.get(0).asText();
        var cookie=issued(login(clerk,code,""));
        assertFalse(cookie.getValue().equals(clerk.session.getValue()));
        assertEquals(401,login(clerk,code,"").getStatus());
        assertEquals(204,send(clerk,"logout",Map.of()).getStatus());
        assertEquals(401,status(clerk.session));
        assertEquals(200,status(cookie));
        db.update("update storefront.admin_sessions set touched_at=now()-interval '21 minutes' where user_id=?",clerk.id);
        assertEquals(401,status(cookie));
        var another=issued(login(clerk,clerk.codes.get(1).asText(),""));
        db.update("""
            update storefront.admin_sessions set started_at=now()-interval '9 hours',expires_at=now()-interval '1 second'
            where user_id=?
            """,clerk.id);
        assertEquals(401,status(another));
    }

    @Test void storeRolesReauthenticationAndSessionRevocation() throws Exception {
        Person staff=create("EMPLOYEE");
        enroll(staff,true);
        var scope=Map.of("store",store);
        assertEquals(200,send(staff,"products",scope).getStatus());
        assertEquals(403,send(staff,"audit",scope).getStatus());
        assertEquals(403,send(staff,"users",scope).getStatus());
        assertEquals(403,change(staff,staff,"ASSIGN","OWNER",""));
        assertEquals(403,send(owner,"change",Map.of("store",store,"action","DISABLE","target",staff.id,
            "confirmation",Factors.token())).getStatus());
        assertEquals(200,status(staff.session));
        assertEquals(200,change(owner,staff,"ASSIGN","MANAGER",""));
        assertEquals(401,status(staff.session));
        staff.session=issued(login(staff,staff.codes.get(0).asText(),""));
        assertEquals(200,send(staff,"overview",scope).getStatus());
        assertEquals(0,json(send(staff,"audit",scope)).size());
        assertEquals(403,change(staff,staff,"ASSIGN","OWNER",""));
        assertEquals(403,send(staff,"change",Map.of("store",store,"action","CREATE","role","OWNER")).getStatus());
        assertEquals(200,change(owner,staff,"REVOKE","MANAGER",""));
        assertEquals(401,status(staff.session));
        staff.session=issued(login(staff,staff.codes.get(1).asText(),""));
        assertEquals(200,change(owner,staff,"DISABLE","MANAGER",""));
        assertEquals(401,status(staff.session));
        assertEquals(401,login(staff,staff.codes.get(2).asText(),"").getStatus());
        assertEquals(200,change(owner,staff,"ACTIVATE","MANAGER",""));
        staff.session=issued(login(staff,staff.codes.get(2).asText(),""));
        assertEquals(200,change(owner,staff,"REMOVE","MANAGER",""));
        assertEquals(401,status(staff.session));
        assertEquals(401,login(staff,staff.codes.get(3).asText(),"").getStatus());
    }

    @Test void passwordAndMfaChangesInvalidateSessions() throws Exception {
        Person p=create("EMPLOYEE");
        enroll(p,true);
        String update=Factors.token();
        assertEquals(200,change(p,p,"PASSWORD","EMPLOYEE",update));
        assertEquals(401,status(p.session));
        assertEquals(401,login(p,p.codes.get(0).asText(),"").getStatus());
        p.password=update;
        p.session=issued(login(p,p.codes.get(0).asText(),""));
        String temporary=Factors.token();
        assertEquals(200,change(owner,p,"RESET_PASSWORD","EMPLOYEE",temporary));
        assertEquals(401,status(p.session));
        p.password=temporary;
        assertEquals(401,login(p,p.codes.get(1).asText(),"").getStatus());
        p.session=issued(login(p,p.codes.get(1).asText(),update));
        p.password=update;
        assertEquals(200,change(owner,p,"RESET_MFA","EMPLOYEE",""));
        assertEquals(401,status(p.session));
        assertEquals(401,login(p,p.codes.get(2).asText(),"").getStatus());
        enroll(p,false);
    }

    @Test void catalogStoreIsolationPaginationAndFilters() throws Exception {
        var stats=json(send(owner,"overview",Map.of("store",store)));
        assertEquals(343,stats.required("total").asInt());
        assertEquals(343,stats.required("active").asInt());
        assertEquals(53,stats.required("photographed").asInt());
        assertEquals(290,stats.required("missing").asInt());
        assertEquals(15,stats.required("categories").asInt());
        for (String field:List.of("variants","hidden","brands","verified","priced"))
            assertEquals(0,stats.required(field).asInt());
        var page=json(send(owner,"products",Map.of("store",store,"page",1)));
        assertEquals(20,page.get("items").size());
        assertEquals(343,page.get("total").asInt());
        var results=json(send(owner,"products",Map.of("store",store,"photo",false,"active",true,"inventory",false)));
        assertEquals(290,results.get("total").asInt());
        var beer=json(send(owner,"products",Map.of("store",store,"category","Beer","search","Bud Light")));
        var product=beer.get("items").get(0).get("id").asText();
        assertEquals(0,json(send(owner,"products",Map.of("store",store,"brand","missing"))).get("total").asInt());
        UUID other=syntheticStore();
        assertEquals(403,send(owner,"detail",Map.of("store",other,"product",product)).getStatus());
        assertEquals(403,send(owner,"overview",Map.of("store",other)).getStatus());
        assertEquals(403,send(owner,"change",Map.of("store",store,"action","ASSIGN","role","OWNER",
            "destination",other,"target",owner.id,"confirmation",owner.password)).getStatus());
        var p=create("EMPLOYEE");
        enroll(p,true);
        grant(p,other);
        assertEquals(0,json(send(p,"overview",Map.of("store",other))).required("total").asInt());
        assertEquals(403,send(p,"detail",Map.of("store",other,"product",product)).getStatus());
        assertEquals(403,change(owner,p,"DISABLE","EMPLOYEE",""));
    }

    private UUID syntheticStore() {
        return db.queryForObject("""
            insert into storefront.stores(store_code,name,street,city,state,postal_code,country,timezone,currency,phone)
            values(gen_random_uuid()::text,'Synthetic','test','test','NV','00000','US','UTC','USD','test') returning id
            """,UUID.class);
    }
    private void grant(Person user,UUID location) {
        db.update("insert into storefront.admin_store_roles(user_id,store_id,role) values(?,?,'OWNER')",user.id,location);
    }

    @Test void lastOwnerSurvivesConcurrentRevocation() throws Exception {
        assertEquals(409,change(owner,owner,"DISABLE","OWNER",""));
        assertEquals(409,change(owner,owner,"ASSIGN","MANAGER",""));
        assertEquals(409,change(owner,owner,"REMOVE","OWNER",""));
        UUID other=syntheticStore();
        var ready=new CyclicBarrier(2);
        try (var pool=Executors.newFixedThreadPool(2)) {
            var outcomes=new ArrayList<Future<Integer>>();
            for(int i=0;i<2;i++) {
                var user=create("EMPLOYEE");
                enroll(user,true);
                db.update("update storefront.admin_store_roles set store_id=?,role='OWNER' where user_id=?",other,user.id);
                outcomes.add(pool.submit(()->{
                    ready.await(15,TimeUnit.SECONDS);
                    return send(user,"change",Map.of("store",other,"action","REMOVE","target",user.id,
                        "confirmation",user.password)).getStatus();
                }));
            }
            var statuses=new ArrayList<Integer>();
            for (var outcome:outcomes) statuses.add(outcome.get(25,TimeUnit.SECONDS));
            Collections.sort(statuses);
            assertEquals(List.of(200,409),statuses);
        }
        assertEquals(1,db.queryForObject("""
            select count(*) from storefront.admin_store_roles where store_id=? and enabled and role='OWNER'
            """,Integer.class,other));
    }

    private UUID fixture(UUID location) {
        grant(owner,location);
        UUID product=db.queryForObject("""
            insert into storefront.products(slug,name,style,description)
            values(gen_random_uuid()::text,'Sample','Test style','Original') returning id
            """,UUID.class);
        db.update("""
            insert into storefront.product_categories(product_id,category_id,is_primary)
            select ?,id,true from storefront.categories where slug='beer'
            """,product);
        db.update("insert into storefront.store_product_listings(store_id,product_id,visible) values(?,?,true)",
            location,product);
        return product;
    }

    private JsonNode editor(Person actor,UUID location,UUID product) throws Exception {
        return json(send(actor,"detail",Map.of("store",location,"product",product))).required("editor");
    }

    private Map<String,Object> edit(Person actor,UUID location,UUID product,Boolean visible) throws Exception {
        var state=editor(actor,location,product);
        var body=new HashMap<String,Object>();
        body.put("store",location);
        body.put("product",product);
        body.put("confirmation",actor.password);
        body.put("revision",state.required("revision"));
        if (visible!=null) body.put("visible",visible);
        else {
            body.put("sharedStores",state.required("sharedStores"));
            body.put("content",Map.of("style","Example","description","New copy",
                "title","New heading","metaDescription","Example summary"));
        }
        return body;
    }

    @Test void sharedContentRequiresEveryOwnerGrantAndAuditsEachStore() throws Exception {
        UUID location=syntheticStore(),other=syntheticStore(),product=fixture(location);
        var before=edit(owner,location,product,null);
        db.update("insert into storefront.store_product_listings(store_id,product_id) values(?,?)",other,product);
        assertEquals(0,editor(owner,location,product).required("sharedStores").size());
        assertEquals(403,send(owner,"edit",before).getStatus());
        grant(owner,other);
        assertEquals(409,send(owner,"edit",before).getStatus());
        var valid=edit(owner,location,product,null);
        String slug=db.queryForObject("select slug from storefront.products where id=?",String.class,product);
        assertEquals(200,send(owner,"edit",valid).getStatus());
        assertEquals(409,send(owner,"edit",valid).getStatus());
        assertEquals(1,db.queryForObject("""
            select count(*) from storefront.catalog_entries where id=? and store_id=? and slug=?
                and description='New copy' and style='Example' and title='New heading'
                and meta_description='Example summary' and name='Sample'
            """,Integer.class,product,location,slug));
        assertEquals(2,db.queryForObject("""
            select count(distinct store_id) from storefront.audit_logs where entity_id=? and actor_id=?
                and entity_type='PRODUCT' and success and action='PRODUCT_EDITED'
                and previous_value='v0' and updated_value like 'v1 STYLE, DESCRIPTION%'
            """,Integer.class,product,owner.id));
        assertEquals(1,db.queryForObject("select count(distinct correlation_id) from storefront.audit_logs where entity_id=?",
            Integer.class,product));
        String history=json(send(owner,"audit",Map.of("store",other))).toString();
        assertFalse(history.contains("New copy") || history.contains("New heading"));
        var clear=edit(owner,location,product,null);
        clear.put("content",Map.of("style","Example","description","New copy","title","","metaDescription",""));
        assertEquals(200,send(owner,"edit",clear).getStatus());
        assertTrue(db.queryForObject("""
            select title is null and meta_description is null and indexable and version=1
            from storefront.product_seo where product_id=?
            """,Boolean.class,product));
    }

    @Test void listingScopeRolesAndOperationalHistory() throws Exception {
        UUID location=syntheticStore(),other=syntheticStore(),product=fixture(location);
        db.update("insert into storefront.store_product_listings(store_id,product_id,visible) values(?,?,true)",other,product);
        Person manager=create("MANAGER"),clerk=create("EMPLOYEE");
        enroll(manager,true);
        enroll(clerk,true);
        for (var person:List.of(manager,clerk)) {
            db.update("update storefront.admin_store_roles set store_id=? where user_id=?",location,person.id);
            assertEquals(403,send(person,"edit",edit(person,location,product,null)).getStatus());
        }
        assertEquals(403,send(clerk,"edit",edit(clerk,location,product,false)).getStatus());
        var hide=edit(manager,location,product,false);
        hide.put("store",other);
        assertEquals(403,send(manager,"edit",hide).getStatus());
        hide.put("store",location);
        assertEquals(200,send(manager,"edit",hide).getStatus());
        assertEquals(409,send(manager,"edit",hide).getStatus());
        assertEquals(other,db.queryForObject("select store_id from storefront.catalog_entries where id=?",UUID.class,product));
        assertEquals(403,send(manager,"edit",edit(manager,location,product,true)).getStatus());
        assertEquals(200,send(owner,"edit",edit(owner,location,product,true)).getStatus());
        var log=json(send(manager,"audit",Map.of("store",location)));
        assertEquals(2,log.size());
        assertEquals("LISTING_PUBLISHED",log.get(0).required("action").asText());
        assertEquals("HIDDEN",log.get(1).required("updated_value").asText());
        assertEquals(403,send(manager,"audit",Map.of("store",other)).getStatus());
    }

    @Test void rejectInvalidOrUnconfirmedEditsAndUnsafePublication() throws Exception {
        UUID location=syntheticStore(),product=fixture(location);
        var body=edit(owner,location,product,null);
        assertEquals(401,send(null,"edit",body).getStatus());
        body.put("confirmation",Factors.token());
        assertEquals(403,send(owner,"edit",body).getStatus());
        body.put("confirmation",owner.password);
        for (String key:List.of("slug","visible","price","active","name")) {
            body.put(key,true);
            assertEquals(400,send(owner,"edit",body).getStatus());
            body.remove(key);
        }
        var revision=body.remove("revision");
        assertEquals(400,send(owner,"edit",body).getStatus());
        body.put("revision",Map.of("listing",0,"seo",-1));
        assertEquals(400,send(owner,"edit",body).getStatus());
        body.put("revision",revision);
        for (Object value:List.of("<b>markup</b>","bad\nline","a".repeat(1201),42)) {
            body.put("content",Map.of("style","Test","description",value,"title","","metaDescription",""));
            assertEquals(400,send(owner,"edit",body).getStatus());
        }
        assertEquals(0,editor(owner,location,product).required("revision").required("product").asInt());
        db.update("update storefront.store_product_listings set visible=false,restricted=true where product_id=?",product);
        assertEquals(400,send(owner,"edit",edit(owner,location,product,true)).getStatus());
        db.update("update storefront.store_product_listings set restricted=false where product_id=?",product);
        // Force an independent duplicate even when running this test alone.
        db.update("""
            with duplicate as (insert into storefront.products(slug,name) values(gen_random_uuid()::text,'SAMPLE') returning id)
            insert into storefront.store_product_listings(store_id,product_id,visible) select ?,id,true from duplicate
            """,location);
        assertEquals(400,send(owner,"edit",edit(owner,location,product,true)).getStatus());
        assertEquals(0,db.queryForObject("select count(*) from storefront.audit_logs where entity_id=?",Integer.class,product));
    }

    @Test void failedAuditRollsBackContentAndMetadata() throws Exception {
        UUID location=syntheticStore(),product=fixture(location);
        var change=edit(owner,location,product,null);
        // Simulate unavailable audit storage for this subject only.
        db.execute("alter table storefront.audit_logs add constraint test_audit_failure check (entity_id <> '"
            +product+"'::uuid) not valid");
        try {
            assertEquals(503,send(owner,"edit",change).getStatus());
            var state=editor(owner,location,product);
            assertEquals("Original",state.required("content").required("description").asText());
            assertEquals(0,state.required("revision").required("product").asLong());
            assertEquals(-1,state.required("revision").required("seo").asLong());
        } finally {
            db.execute("alter table storefront.audit_logs drop constraint test_audit_failure");
        }
    }

    @Test void simultaneousEditsCommitOnlyOnce() throws Exception {
        UUID location=syntheticStore(),product=fixture(location);
        var edit=edit(owner,location,product,null);
        var ready=new CyclicBarrier(2);
        try (var pool=Executors.newFixedThreadPool(2)) {
            Callable<Integer> save=()->{
                ready.await(15,TimeUnit.SECONDS);
                return send(owner,"edit",edit).getStatus();
            };
            var a=pool.submit(save);
            var b=pool.submit(save);
            assertEquals(Set.of(200,409),Set.of(a.get(25,TimeUnit.SECONDS),b.get(25,TimeUnit.SECONDS)));
        }
        assertEquals(1,db.queryForObject("select count(*) from storefront.audit_logs where entity_id=?",Integer.class,product));
    }


    @AfterEach void clearMailbox() {
        mail.enabled=false;
        mail.reject=false;
        mail.code=null;
        mail.destination=null;
    }

    @org.springframework.boot.test.context.TestConfiguration
    static class MailConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        Mailbox mailbox() { return new Mailbox(); }
    }

    static class Mailbox implements com.peavine.site.authentication.StaffMail {
        boolean enabled,reject;
        String code,destination;
        public boolean enabled() { return enabled; }
        public void sendCode(String email,String value) throws java.io.IOException {
            if (reject || !enabled) throw new java.io.IOException("Unavailable");
            destination=email;
            code=value;
        }
    }

    @Autowired Mailbox mail;

    private Cookie requestEmail(Person person) throws Exception {
        mail.enabled=true;
        var result=login(person,"","");
        var body=json(result);
        assertEquals("email",body.required("step").asText());
        assertFalse(body.has("key") || body.has("codes"));
        assertTrue(mail.code.matches("[0-9]{6}") && mail.destination.equals(person.email));
        assertFalse(body.toString().contains(mail.code) || body.toString().contains(person.email));
        assertNull(result.getCookie("PV_STAFF"));
        Cookie cookie=result.getCookie("PV_EMAIL");
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly() && cookie.getSecure());
        assertEquals("Strict",cookie.getAttribute("SameSite"));
        assertEquals(300,cookie.getMaxAge());
        return cookie;
    }

    @Test void emailReplacesPendingAppSetupThenProtectsEveryLogin() throws Exception {
        Person p=create("EMPLOYEE");
        assertTrue(json(login(p,"","")).has("key"));
        Cookie challenge=requestEmail(p);
        assertTrue(db.queryForObject("""
            select sealed_seed is null and enrolled_at is null and email_verified_at is null
            from storefront.admin_users where email=?
            """,Boolean.class,p.email));
        String next=Factors.token();
        assertEquals(401,login(p,mail.code,next).getStatus());
        var success=login(p,mail.code,next,challenge);
        p.session=issued(success);
        p.password=next;
        assertEquals(200,status(p.session));
        p.codes=json(success).required("codes");
        assertEquals(8,p.codes.size());
        assertEquals(401,login(p,mail.code,"",challenge).getStatus());
        assertTrue(db.queryForObject("""
            select email_verified_at is not null and not must_change from storefront.admin_users where email=?
            """,Boolean.class,p.email));
        var history=db.queryForObject("""
            select string_agg(concat(action,previous_value,updated_value),' ') from storefront.audit_logs
            where entity_id=(select id from storefront.admin_users where email=?)
            """,String.class,p.email);
        assertTrue(history.contains("EMAIL_CODE_SENT") && history.contains("EMAIL_VERIFIED"));
        assertFalse(history.contains(mail.code) || history.contains(p.email) || history.contains(challenge.getValue()));
        Cookie fresh=requestEmail(p);
        assertFalse(json(login(p,mail.code,"",fresh)).required("codes").elements().hasNext());
        mail.enabled=false;
        assertEquals(502,login(p,"","").getStatus());
        assertEquals("recovery",json(send(null,"login",Map.of("email",p.email,"password",next,
            "recovery",true))).required("step").asText());
        issued(login(p,p.codes.get(0).asText(),""));
    }

    @Test void emailDeliveryRejectsBadCredentialsAndFailsClosed() throws Exception {
        Person p=create("MANAGER");
        mail.enabled=true;
        assertEquals("verify",json(login(owner,"","")).required("step").asText());
        assertEquals(401,send(null,"login",Map.of("email",p.email,"password",Factors.token())).getStatus());
        assertNull(mail.code);
        mail.reject=true;
        var failed=login(p,"","");
        assertEquals(502,failed.getStatus());
        assertNull(failed.getCookie("PV_EMAIL"));
        assertNull(failed.getCookie("PV_STAFF"));
        assertEquals(0,db.queryForObject("""
            select count(*) from storefront.admin_email_challenges where user_id=(
            select id from storefront.admin_users where email=?)
            """,Integer.class,p.email));
        assertEquals(401,login(p,"111111",Factors.token()).getStatus());
    }

    @Test void emailResendExpiryAndRevocation() throws Exception {
        Person p=create("EMPLOYEE");
        Cookie first=requestEmail(p);
        String original=mail.code;
        var limited=login(p,"","");
        assertEquals(429,limited.getStatus());
        assertEquals("60",limited.getHeader("Retry-After"));
        p.id=db.queryForObject("select id from storefront.admin_users where email=?",UUID.class,p.email);
        db.update("update storefront.admin_email_challenges set sent_at=now()-interval '61 seconds' where user_id=?",p.id);
        Cookie second=requestEmail(p);
        assertEquals(401,login(p,original,Factors.token(),first).getStatus());
        db.update("update storefront.admin_email_challenges set expires_at=now()-interval '1 second' where user_id=?",p.id);
        assertEquals(401,login(p,mail.code,Factors.token(),second).getStatus());
        Cookie third=requestEmail(p);
        assertEquals(200,change(owner,p,"REVOKE","EMPLOYEE",""));
        assertEquals(401,login(p,mail.code,Factors.token(),third).getStatus());
    }

    @Test void emailGuessLimitAndConcurrentConsumption() throws Exception {
        Person p=create("EMPLOYEE");
        Cookie cookie=requestEmail(p);
        String wrong=mail.code.equals("111111")?"222222":"111111";
        for (int i=0;i<5;i++) assertEquals(401,login(p,wrong,Factors.token(),cookie).getStatus());
        assertEquals(401,login(p,mail.code,Factors.token(),cookie).getStatus());

        Person second=create("EMPLOYEE");
        Cookie challenge=requestEmail(second);
        var barrier=new CyclicBarrier(2);
        try (var pool=Executors.newFixedThreadPool(2)) {
            Callable<Integer> verify=()->{
                barrier.await(10,TimeUnit.SECONDS);
                return login(second,mail.code,Factors.token(),challenge).getStatus();
            };
            var a=pool.submit(verify);
            var b=pool.submit(verify);
            assertEquals(Set.of(200,401),Set.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)));
        }
    }

}
