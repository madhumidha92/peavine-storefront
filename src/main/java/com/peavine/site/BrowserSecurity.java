package com.peavine.site;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@org.springframework.core.annotation.Order(-110)
class BrowserSecurity extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        response.setHeader("Content-Security-Policy",
                "default-src 'self'; img-src 'self' data:; script-src 'self' https://challenges.cloudflare.com; "
                + "style-src 'self' 'unsafe-inline'; frame-src https://challenges.cloudflare.com; "
                + "connect-src 'self' https://challenges.cloudflare.com; form-action 'self'; "
                + "base-uri 'none'; object-src 'none'; frame-ancestors 'none'");
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) response.setHeader("Cache-Control", "no-store");
        String id = request.getHeader("X-Request-ID");
        if (id == null || !id.matches("[a-f0-9]{32}")) id = java.util.UUID.randomUUID().toString().replace("-", "");
        response.setHeader("X-Request-ID", id);
        response.setHeader("X-Frame-Options", "DENY");
        try (var ignored = org.slf4j.MDC.putCloseable("request_id", id)) {
            try {
                chain.doFilter(request, response);
            } finally {
                org.slf4j.LoggerFactory.getLogger(BrowserSecurity.class)
                    .atInfo().addKeyValue("status", response.getStatus()).log("request_completed");
            }
        }
    }
}
