package com.peavine.site;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class SiteApi {
    private static final int MAX_BODY = 12_000;
    private static final Pattern EMAIL = Pattern.compile(
            "^[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]{1,64}@[A-Za-z0-9-]+(?:\\.[A-Za-z0-9-]+)+$");
    private static final Pattern PERSONAL = Pattern.compile(
            "[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}|(?:\\d[() .+-]*){9}", Pattern.CASE_INSENSITIVE);
    private static final String SEND_FAILED = "Message could not be sent. Please try again or call (775) 357-9631.";

    private final SiteSettings settings;
    private final UpstreamClient upstream;
    private final ObjectMapper mapper;
    SiteApi(SiteSettings settings, UpstreamClient upstream, ObjectMapper mapper) {
        this.settings = settings;
        this.upstream = upstream;
        this.mapper = mapper;
    }

    @GetMapping("/settings")
    Map<String, Object> settings() {
        boolean chat = settings.chatEnabled(), contact = settings.contactEnabled();
        return Map.of("chat", chat, "contact", contact, "siteKey", chat || contact ? settings.turnstileSiteKey() : "");
    }

    @GetMapping("/health")
    Map<String, String> health() { return Map.of("status", "ok"); }

    @PostMapping(value = "/contact", consumes = "application/json")
    ResponseEntity<Map<String, Object>> contact(HttpServletRequest request) {
        if (!settings.contactEnabled()) {
            return problem(503, "Online messages aren’t enabled yet. Please call (775) 357-9631.");
        }
        if (!allowedOrigin(request)) return problem(403, "Please use the Peavine website.");
        var data = body(request);
        if (data == null) return problem(400, "Invalid request.");
        String name = field(data, "name", 80), email = field(data, "email", 180),
                message = field(data, "message", 1800), token = field(data, "token", 2048);
        if (name.isEmpty() || !EMAIL.matcher(email).matches() || message.isEmpty())
            return problem(400, "Enter your name, a valid email, and a message.");
        if (token.isEmpty()) return problem(400, "Complete the security check and try again.");
        try {
            if (!upstream.verify(token, "contact")) return problem(403, "The security check didn’t pass. Please try again.");
            upstream.send(name, email, message);
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (IOException e) {
            return problem(502, SEND_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return problem(503, SEND_FAILED);
        }
    }

    @PostMapping(value = "/chat", consumes = "application/json")
    ResponseEntity<Map<String, Object>> chat(HttpServletRequest request) {
        if (!settings.chatEnabled()) return problem(503, "The AI shopping guide isn’t enabled yet.");
        if (!allowedOrigin(request)) return problem(403, "Please use the Peavine website.");
        var data = body(request);
        if (data == null) return problem(400, "Invalid request.");
        String question = field(data, "question", 500), token = field(data, "token", 2048);
        if (question.isEmpty()) return problem(400, "Enter a question up to 500 characters.");
        if (PERSONAL.matcher(question).find()) return problem(400, "Remove personal information and try again.");
        if (token.isEmpty()) return problem(400, "Complete the security check and try again.");
        try {
            if (!upstream.verify(token, "chat")) return problem(403, "The security check didn’t pass. Please try again.");
            String answer = upstream.answer(question);
            return answer.isBlank() ? ResponseEntity.ok(Map.of("fallback", true))
                    : ResponseEntity.ok(Map.of("answer", answer, "fallback", false));
        } catch (IOException e) {
            return ResponseEntity.ok(Map.of("fallback", true));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResponseEntity.ok(Map.of("fallback", true));
        }
    }

    private boolean allowedOrigin(HttpServletRequest request) {
        return settings.publicOrigin().equals(request.getHeader("Origin"));
    }

    private JsonNode body(HttpServletRequest request) {
        try {
            if (request.getContentLengthLong() > MAX_BODY) return null;
            byte[] bytes = request.getInputStream().readNBytes(MAX_BODY + 1);
            if (bytes.length > MAX_BODY) return null;
            var value = mapper.readTree(bytes);
            return value != null && value.isObject() ? value : null;
        } catch (IOException ignored) {
            return null;
        }
    }

    private static String field(JsonNode data, String key, int max) {
        var node = data.path(key);
        if (!node.isTextual()) return "";
        var value = node.asText().strip();
        return value.length() > max ? "" : value;
    }

    private static ResponseEntity<Map<String, Object>> problem(int status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
