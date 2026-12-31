package com.peavine.site;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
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
        chain.doFilter(request, response);
    }
}
