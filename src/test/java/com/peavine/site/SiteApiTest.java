package com.peavine.site;

import java.io.IOException;
import com.peavine.site.catalog.model.Product;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.junit.jupiter.api.Test;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.containsString;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "peavine.public-origin=https://peavine.example",
    "peavine.turnstile-site-key=test-site", "peavine.turnstile-secret-key=secret-stays-server-side",
    "peavine.openai-api-key=test-openai", "peavine.resend-api-key=test-resend",
    "peavine.contact-from=Website <site@example.org>", "peavine.contact-to=team@example.org",
    "peavine.pickup-enabled=true", "peavine.pickup-sms-to=+12025550140",
    "peavine.twilio-account-sid=AC11111111111111111111111111111111",
    "peavine.twilio-api-key-sid=SK11111111111111111111111111111111",
    "peavine.twilio-api-key-secret=test-only",
    "peavine.twilio-messaging-service-sid=MG11111111111111111111111111111111"
})
@Testcontainers
@AutoConfigureMockMvc
class SiteApiTest {
    private static final String ORIGIN = "https://peavine.example";
    private static final String MESSAGE = """
            {"name":"Visitor","email":"visitor@example.org","message":"Do you carry this?","token":"contact-test"}
            """;
    @Container
    static final PostgreSQLContainer<?> PG = new PostgreSQLContainer<>("postgres:17-alpine")
        .withTmpFs(java.util.Map.of("/var/lib/postgresql/data","rw,size=256m"));

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", PG::getJdbcUrl);
        properties.add("spring.datasource.username", PG::getUsername);
        properties.add("spring.datasource.password", PG::getPassword);
        properties.add("spring.flyway.placeholders.legacyUpgrade", () -> "false");
    }

    @Autowired EntityManagerFactory entities;
    @Autowired MockMvc mvc;
    @Autowired TestUpstream upstream;

    @Test void staleWriterCannotOverwriteAnotherCommitAndRollbackDiscardsEdits() {
        try (var first = entities.createEntityManager(); var second = entities.createEntityManager()) {
            first.getTransaction().begin();
            var original = first.createQuery("from Product where slug='bud-light'",Product.class).getSingleResult();
            second.getTransaction().begin();
            var current = second.find(Product.class,original.id());
            current.rename("Transient");
            second.flush();
            second.getTransaction().rollback();
            second.clear();
            second.getTransaction().begin();
            current = second.find(Product.class,original.id());
            assertEquals(original.name(),current.name());
            current.rename("Committed");
            second.getTransaction().commit();
            try {
                original.rename("Stale");
                assertThrows(OptimisticLockException.class,first::flush);
                first.getTransaction().rollback();
                first.clear();
                assertEquals("Committed",first.find(Product.class,current.id()).name());
            } finally {
                second.getTransaction().begin();
                current.rename("Bud Light");
                second.getTransaction().commit();
            }
        }
    }

    @Test void catalogContractRetainsReferenceFieldsAndPhotoCredits() throws Exception {
        var mapper = new ObjectMapper();
        var expected = mapper.readTree(new org.springframework.core.io.ClassPathResource(
            "static/catalog.json").getContentAsByteArray());
        var bySlug = new java.util.HashMap<String,com.fasterxml.jackson.databind.JsonNode>();
        var response = mvc.perform(get("/catalog.json")).andExpect(status().isOk()).andReturn().getResponse();
        for (var item : mapper.readTree(response.getContentAsByteArray())) {
            assertNull(bySlug.put(item.required("slug").asText(),item));
            assertFalse(item.has("price") || item.has("inventory") || item.has("version"));
        }
        assertEquals(343,bySlug.size());
        for (var seed : expected) {
            var actual = bySlug.get(seed.required("slug").asText());
            assertNotNull(actual);
            seed.fields().forEachRemaining(field -> assertEquals(field.getValue(),actual.get(field.getKey())));
        }
        var photos = mvc.perform(get("/catalog-photos.json")).andExpect(status().isOk()).andReturn().getResponse();
        var legacy = mapper.readTree(photos.getContentAsByteArray());
        assertEquals(53,legacy.size());
        for (var item : bySlug.values()) {
            if (item.has("photo")) assertEquals(item.get("photo"),legacy.get(item.get("name").asText()));
        }
    }

    @TestConfiguration
    static class TestProviders {
        @Bean @Primary
        TestUpstream testUpstream(SiteSettings settings, ObjectMapper mapper) {
            return new TestUpstream(settings, mapper);
        }
    }

    static class TestUpstream extends UpstreamClient {
        boolean verified, deliveryFails;
        int checks, answers;
        List<String> delivery;
        String alert;
        boolean alertFails;

        TestUpstream(SiteSettings settings, ObjectMapper mapper) { super(settings, mapper); }
        @Override boolean verify(String token, String action) { checks++; return verified; }
        @Override void send(String name, String email, String message) throws IOException {
            if (deliveryFails) throw new IOException("Test provider failure");
            delivery = List.of(name, email, message);
        }
        @Override void sendPickupEmail(String name,String phone,String email,String id,String reference,List<String> lines) throws IOException {
            if(deliveryFails)throw new IOException("Simulated provider failure");
            delivery=List.of(name,phone,email,lines.getFirst());
        }
        @Override void sendPickupAlert(PickupSettings config,String reference) throws IOException {
            if(alertFails)throw new IOException("Simulated alert failure");
            alert=reference;
        }
        @Override String answer(String question) { answers++; return "Try a crisp white wine."; }
    }

    @BeforeEach void reset() {
        upstream.verified = false;
        upstream.deliveryFails = false;
        upstream.checks = upstream.answers = 0;
        upstream.delivery = null;
        upstream.alert = null;
        upstream.alertFails = false;
    }

    @Test void publicSettingsExposeNoPrivateConfiguration() throws Exception {
        mvc.perform(get("/api/settings")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"contact\":true,\"chat\":true,\"siteKey\":\"test-site\"}", JsonCompareMode.STRICT));
    }

    @Test void storeAssetsAndHealthAreServed() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("4794 N Virginia St")))
                .andExpect(content().string(containsString("8 AM–10 PM")))
                .andExpect(content().string(containsString("8 AM–11 PM")));
        mvc.perform(get("/guide.mjs")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("javascript")));
        mvc.perform(get("/hero.webp")).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("image/webp")));
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(get("/api/tobacco-reference")).andExpect(status().isNotFound());
        mvc.perform(get("/catalog.html")).andExpect(status().isOk()).andExpect(content().string(containsString("Recommended assortment")));
        mvc.perform(get("/catalog.json")).andExpect(status().isOk()).andExpect(jsonPath("$[0].name").isString());
        mvc.perform(get("/catalog-search.mjs")).andExpect(status().isOk()).andExpect(header().string("Content-Type", containsString("javascript")));
    }

    @Test void contactPassesValidatedReplyAddressAndOffersNoFalseSuccess() throws Exception {
        upstream.verified = true;
        mvc.perform(post("/api/contact").header("Origin", ORIGIN).contentType("application/json").content(MESSAGE))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
        assertEquals(List.of("Visitor", "visitor@example.org", "Do you carry this?"), upstream.delivery);
        upstream.deliveryFails = true;
        mvc.perform(post("/api/contact").header("Origin", ORIGIN).contentType("application/json").content(MESSAGE))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.ok").doesNotExist());
    }

    @Test void rejectsCrossOriginAndOversizedRequestsWithoutProviderCalls() throws Exception {
        mvc.perform(post("/api/contact").header("Origin", "https://other.example").contentType("application/json")
                .content(MESSAGE)).andExpect(status().isForbidden());
        mvc.perform(post("/api/contact").header("Origin", ORIGIN).contentType("application/json")
                .content(" ".repeat(12_001))).andExpect(status().isBadRequest());
        assertEquals(0, upstream.checks);
        assertNull(upstream.delivery);
    }

    @Test void failedSpamCheckStopsDelivery() throws Exception {
        upstream.verified = false;
        mvc.perform(post("/api/contact").header("Origin", ORIGIN).contentType("application/json")
                .content(MESSAGE)).andExpect(status().isForbidden());
        assertNull(upstream.delivery);
    }

    @Test void chatReturnsAnswerButDoesNotPassEmailAddressesToProvider() throws Exception {
        upstream.verified = true;
        mvc.perform(post("/api/chat").header("Origin", ORIGIN).contentType("application/json")
                .content("{\"question\":\"What goes with salmon?\",\"token\":\"chat-test\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.answer").value("Try a crisp white wine."));
        mvc.perform(post("/api/chat").header("Origin", ORIGIN).contentType("application/json")
                .content("{\"question\":\"Email me at visitor@example.org\",\"token\":\"chat-test\"}"))
                .andExpect(status().isBadRequest());
        assertEquals(1, upstream.answers);
    }
    private static final String PICKUP = """
            {"name":"Visitor","phone":"775-555-0142","email":"customer@example.org","adult":true,
             "items":[{"name":"Bud Light","quantity":2}],"requestId":"200fa305-8c84-4a91-9031-d803e8f7b640",
             "token":"test-pickup"}
            """;

    @Test void pickupSendsDetailsToInboxAndOnlyReferenceToOwnerSms() throws Exception {
        upstream.verified=true;
        mvc.perform(get("/api/pickup/settings")).andExpect(status().isOk())
            .andExpect(content().json("{\"enabled\":true,\"siteKey\":\"test-site\"}",JsonCompareMode.STRICT));
        mvc.perform(post("/api/pickup").header("Origin",ORIGIN).contentType("application/json").content(PICKUP))
            .andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("P-200FA3058C84"));
        assertEquals(List.of("Visitor","+17755550142","customer@example.org","2 x Bud Light"),upstream.delivery);
        assertEquals("P-200FA3058C84",upstream.alert);
    }

    @Test void pickupRejectsNoncatalogItemsAndDoesNotDiscardAcceptedEmailIfSmsFails() throws Exception {
        upstream.verified=true;
        mvc.perform(post("/api/pickup").header("Origin",ORIGIN).contentType("application/json")
            .content(PICKUP.replace("Bud Light","Unlisted tobacco item"))).andExpect(status().isBadRequest());
        assertEquals(0,upstream.checks);
        upstream.alertFails=true;
        mvc.perform(post("/api/pickup").header("Origin",ORIGIN).contentType("application/json")
            .content(PICKUP.replace("200fa305","201fa305"))).andExpect(status().isOk());
        assertNotNull(upstream.delivery);
        assertNull(upstream.alert);
    }

    @Test void probesAndSafeErrors() throws Exception {
        for (String path : List.of("/api/health/live", "/api/health/ready")) {
            mvc.perform(get(path)).andExpect(status().isOk())
                .andExpect(header().exists("X-Request-ID"))
                .andExpect(content().json("{\"status\":\"ok\"}", JsonCompareMode.STRICT));
        }
        mvc.perform(post("/api/contact").contentType("text/plain").content("private"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(content().string(org.hamcrest.Matchers.not(containsString("private"))));
    }
}
