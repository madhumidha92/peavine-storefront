package com.peavine.site;

import java.sql.DriverManager;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class MigrationTest {
    @Container
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:17-alpine")
        .withTmpFs(java.util.Map.of("/var/lib/postgresql/data","rw,size=256m"));

    private static String url(String name) {
        return "jdbc:postgresql://" + PG.getHost() + ":" + PG.getMappedPort(5432) + "/" + name;
    }

    private JdbcTemplate create(String db) throws Exception {
        try (var connection = DriverManager.getConnection(PG.getJdbcUrl(), PG.getUsername(), PG.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("create database " + db);
        }
        return new JdbcTemplate(new DriverManagerDataSource(url(db),PG.getUsername(),PG.getPassword()));
    }

    private int migrate(String db, boolean upgrade) {
        return Flyway.configure().dataSource(url(db),PG.getUsername(),PG.getPassword())
            .schemas("storefront").defaultSchema("storefront").baselineOnMigrate(false).group(true)
            .placeholders(Map.of("legacyUpgrade",Boolean.toString(upgrade)))
            .load().migrate().migrationsExecuted;
    }

    private void shell(String... command) throws Exception {
        var result = PG.execInContainer(command);
        assertEquals(0, result.getExitCode(), result.getStderr());
    }

    @Test void storeAndVariantRules() throws Exception {
        var db=create("commerce");
        migrate("commerce",false);
        var sql=new org.springframework.core.io.ClassPathResource("commerce.sql");
        db.execute(sql.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test void upgradePhaseTwoWithoutChangingCatalogOrCreatingAccounts() throws Exception {
        var db=create("phase_two");
        var phaseTwo=Flyway.configure().dataSource(url("phase_two"),PG.getUsername(),PG.getPassword())
            .schemas("storefront").defaultSchema("storefront").baselineOnMigrate(false).group(true)
            .placeholders(Map.of("legacyUpgrade","false")).target("4").load();
        assertEquals(4,phaseTwo.migrate().migrationsExecuted);
        String fingerprint="select md5(string_agg(to_jsonb(e)::text,',' order by slug)) from storefront.catalog_entries e";
        var before=db.queryForObject(fingerprint,String.class);
        assertEquals(2,migrate("phase_two",false));
        assertEquals(0,migrate("phase_two",false));
        assertEquals(before,db.queryForObject(fingerprint,String.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.admin_users",Integer.class));
    }

    @Test void v6PreservesPendingAndConfirmedAuthenticatorAccounts() throws Exception {
        var db=create("staff_v5");
        Flyway.configure().dataSource(url("staff_v5"),PG.getUsername(),PG.getPassword())
            .schemas("storefront").defaultSchema("storefront").baselineOnMigrate(false).group(true)
            .placeholders(Map.of("legacyUpgrade","false")).target("5").load().migrate();
        db.update("""
            insert into storefront.admin_users(email,display_name,password_hash,sealed_seed,enrolled_at,enrollment_started)
            values('pending@example.test','Pending','unused',uuid_send(gen_random_uuid()),null,now()),
                  ('confirmed@example.test','Confirmed','unused',uuid_send(gen_random_uuid()),now(),null)
            """);
        String fingerprint="select md5(string_agg((to_jsonb(u)-'email_verified_at')::text,',' order by id)) from storefront.admin_users u";
        var before=db.queryForObject(fingerprint,String.class);
        assertEquals(1,migrate("staff_v5",false));
        assertEquals(before,db.queryForObject(fingerprint,String.class));
        assertEquals(0,db.queryForObject("select count(email_verified_at) from storefront.admin_users",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.admin_email_challenges",Integer.class));
    }

    @Test void freshMigrationAndDeletionSurviveRerun() throws Exception {
        var db=create("fresh");
        assertEquals(6,migrate("fresh",false));
        assertEquals(343,db.queryForObject("select count(*) from storefront.products",Integer.class));
        assertEquals(53,db.queryForObject("select count(*) from storefront.product_images",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.product_variants",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.store_inventory",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.product_prices",Integer.class));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var manifest = mapper.readTree(new org.springframework.core.io.ClassPathResource(
            "static/catalog-photos.json").getContentAsByteArray());
        var hash = java.security.MessageDigest.getInstance("SHA-256");
        for (var row : db.queryForList("select p.name,i.* from storefront.product_images i join storefront.products p on p.id=i.product_id")) {
            var photo=manifest.required((String) row.get("name"));
            assertEquals(photo.required("credit").asText(),row.get("credit"));
            assertEquals(photo.required("license").asText(),row.get("license_url"));
            assertEquals(photo.required("source").asText(),row.get("source_url"));
            assertEquals(photo.required("file").asText(),row.get("storage_key"));
            var file=new org.springframework.core.io.ClassPathResource("static/photos/"+row.get("storage_key"));
            assertEquals(java.util.HexFormat.of().formatHex(hash.digest(file.getContentAsByteArray())),row.get("sha256"));
        }
        assertEquals(15,db.queryForObject("select count(*) from storefront.categories",Integer.class));
        db.update("delete from storefront.store_product_listings where product_id=(select id from storefront.products where slug='hoegaarden-belgian-white')");
        db.update("delete from storefront.product_images where product_id=(select id from storefront.products where slug='hoegaarden-belgian-white')");
        db.update("delete from storefront.products where slug='hoegaarden-belgian-white'");
        assertEquals(0,migrate("fresh",false));
        assertEquals(342,db.queryForObject("select count(*) from storefront.products",Integer.class));
    }

    @Test void restoreEditedLegacyAndCheckAssociations() throws Exception {
        var legacy=create("phaseone");
        legacy.execute("""
            create table products(slug text primary key,info jsonb not null,
                visible boolean not null default true,check(info->>'slug'=slug))
            """);
        var seed=new org.springframework.core.io.ClassPathResource("static/catalog.json");
        legacy.update("""
            insert into products(slug,info)
            select p->>'slug',p from jsonb_array_elements(?::jsonb) p
            """,seed.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        legacy.update("""
            update products set info=info || '{"name":"Edited label","extra":42,"style":"Sample","description":"Edited"}'
            where slug='bud-light'
            """);
        legacy.update("update products set visible=false where slug='hoegaarden-belgian-white'");
        legacy.update("insert into products values ('only-here','{\"name\":\"Private edition\",\"category\":\"Beer\"}',true)");
        assertEquals(344,legacy.queryForObject("select count(*) from products",Integer.class));
        var db=create("restored");
        shell("pg_dump","-U",PG.getUsername(),"-Fc","-f","/tmp/legacy.dump","phaseone");
        shell("pg_restore","-U",PG.getUsername(),"--exit-on-error","-d","restored","/tmp/legacy.dump");
        assertThrows(FlywayException.class,() -> migrate("restored",false));
        assertEquals(6,migrate("restored",true));
        assertEquals(0,migrate("restored",false));
        assertEquals(344,db.queryForObject("select count(*) from storefront.products",Integer.class));
        assertEquals(343,db.queryForObject("select count(*) from storefront.catalog_entries",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.catalog_entries where slug='hoegaarden-belgian-white'",Integer.class));
        assertEquals("42",db.queryForObject("select info->>'extra' from public.products where slug='bud-light'",String.class));
        assertEquals(1,db.queryForObject("select count(*) from storefront.products where slug='only-here' and style is null",Integer.class));
        assertEquals(1,db.queryForObject("select count(*) from storefront.catalog_entries where slug='bud-light' and name='Edited label' and description='Edited' and style='Sample'", Integer.class));
        db.update("update storefront.products set name='Second edit' where slug='bud-light'");
        assertEquals("31655422.webp",db.queryForObject("select storage_key from storefront.catalog_entries where name='Second edit' and slug='bud-light'",String.class));
        assertEquals(53,db.queryForObject("select count(*) from storefront.product_images",Integer.class));
        assertTrue(db.queryForObject("select alias from storefront.product_aliases",String.class).contains("Hoegarden"));
    }

    @Test void noLegacyRowsAreRecreatedWhenSeedSlugsAreAbsent() throws Exception {
        var db=create("sparse");
        db.execute("""
            create table products(slug text primary key,info jsonb not null,
                visible boolean not null default true,check(info->>'slug'=slug))
            """);
        db.execute("""
            insert into products values('custom', '{"name":"Added","category":"Wine",
              "aliases":["Custom label","Alternative"],"gtin":"000000000012"}',true)
            """);
        assertEquals(6,migrate("sparse",true));
        assertEquals(0,migrate("sparse",false));
        assertEquals(1,db.queryForObject("select count(*) from storefront.products",Integer.class));
        assertEquals("Custom label Alternative",db.queryForObject(
            "select aliases from storefront.catalog_entries where slug='custom'",String.class));
        assertEquals("000000000012",db.queryForObject(
            "select reference_gtin from storefront.products",String.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.product_images",Integer.class));
        assertEquals(0,db.queryForObject("select count(*) from storefront.product_variants",Integer.class));
    }

    @Test void refusesUnknownDatabaseAndWrongLegacyShape() throws Exception {
        var db=create("foreign_data");
        db.execute("create table unrelated(a int)");
        assertThrows(FlywayException.class,()->migrate("foreign_data",false));
        assertNull(db.queryForObject("select to_regclass('storefront.products')::text",String.class));
        create("malformed").execute("create table products(slug text,info jsonb,visible boolean)");
        assertThrows(FlywayException.class,()->migrate("malformed",true));
    }
}
