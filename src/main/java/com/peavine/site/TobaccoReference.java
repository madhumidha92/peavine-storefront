package com.peavine.site;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class TobaccoReference {
    private final JsonNode brands;
    private final boolean privateDraft;

    TobaccoReference(ObjectMapper mapper, @Value("${peavine.tobacco-reference:false}") boolean privateDraft) throws IOException {
        this.privateDraft = privateDraft;
        try (var stream = new ClassPathResource("tobacco-reference.json").getInputStream()) {
            brands = mapper.readTree(stream);
        }
    }
    @GetMapping("/api/tobacco-reference")
    ResponseEntity<JsonNode> reference() {
        return privateDraft ? ResponseEntity.ok(brands) : ResponseEntity.notFound().build();
    }
}
