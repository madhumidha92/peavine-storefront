package com.peavine.site.authentication;

import com.peavine.site.audit.Audit;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.csrf.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class StaffSecurity {
    @Bean PasswordEncoder encoder() { return new Argon2PasswordEncoder(16,32,1,19456,2); }

    @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
    @Bean @Order(1)
    SecurityFilterChain staff(HttpSecurity http, Sessions sessions, Audit audit,
                              @Value("${peavine.public-origin}") String origin) throws Exception {
        var csrf=new CookieCsrfTokenRepository();
        csrf.setCookieName("PV_CSRF");
        csrf.setCookieCustomizer(c->c.httpOnly(true).path("/admin").sameSite("Strict").secure(sessions.secure));
        var filter=new OncePerRequestFilter() {
            @Override protected void doFilterInternal(HttpServletRequest r,HttpServletResponse out,FilterChain chain)
                    throws IOException, ServletException {
                out.setHeader("Cache-Control","private, no-store");
                out.setHeader("X-Robots-Tag","noindex, nofollow");
                if (r.getQueryString()!=null || (!r.getMethod().equals("GET") &&
                    (origin.isBlank() || !origin.equals(r.getHeader("Origin"))))) {
                    audit.denied(null,null);
                    out.setStatus(403);
                    return;
                }
                UUID id;
                try { id=sessions.authenticate(r); }
                catch (org.springframework.dao.DataAccessException ex) { out.setStatus(503); return; }
                if (id!=null) {
                    r.setAttribute("staff",id);
                    SecurityContextHolder.getContext().setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(id,null,List.of()));
                }
                chain.doFilter(r,out);
            }
        };
        return http.securityMatcher("/admin/**")
            // Restoring a database session is not a new login. A servlet session strategy
            // would discard the CSRF cookie on every successful request.
            .sessionManagement(s->s.disable())
            .securityContext(s->s.securityContextRepository(new NullSecurityContextRepository()))
            .requestCache(c->c.disable()).logout(c->c.disable())
            .csrf(c->c.csrfTokenRepository(csrf))
            .addFilterBefore(filter,CsrfFilter.class)
            .authorizeHttpRequests(a->a
                .requestMatchers(HttpMethod.GET,"/admin/api/csrf").permitAll()
                .requestMatchers(HttpMethod.POST,"/admin/api/login").permitAll()
                .requestMatchers(HttpMethod.GET,"/admin/api/me").authenticated()
                .requestMatchers(HttpMethod.POST,"/admin/api/logout","/admin/api/change","/admin/api/overview",
                    "/admin/api/edit","/admin/api/products","/admin/api/detail","/admin/api/users","/admin/api/audit").authenticated()
                .anyRequest().denyAll())
            .exceptionHandling(e->e
                .authenticationEntryPoint((r,out,x)->{audit.denied(null,null);out.setStatus(401);})
                .accessDeniedHandler((r,out,x)->{audit.denied((UUID)r.getAttribute("staff"),null);out.setStatus(403);}))
            .build();
    }

    // Public forms have their own origin, content-type, age and provider checks. No staff cookie is read.
    @org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
    @Bean SecurityFilterChain storefront(HttpSecurity http) throws Exception {
        return http.csrf(c->c.disable()).logout(c->c.disable()).requestCache(c->c.disable())
            .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a->a.requestMatchers("/api/admin/**","/actuator/**").denyAll()
                .anyRequest().permitAll()).build();
    }
}
