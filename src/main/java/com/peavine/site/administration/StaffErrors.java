package com.peavine.site.administration;

import com.peavine.site.audit.Audit;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

@Order(1)
@RestControllerAdvice(basePackages="com.peavine.site.administration")
class StaffErrors {
    private final Audit audit;
    StaffErrors(Audit audit) { this.audit=audit; }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Void> deny(HttpServletRequest r) {
        audit.denied((UUID)r.getAttribute("staff"),null);
        return ResponseEntity.status(403).build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Void> invalid() { return ResponseEntity.badRequest().build(); }
}
