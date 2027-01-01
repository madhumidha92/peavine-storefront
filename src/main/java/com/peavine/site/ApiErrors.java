package com.peavine.site;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String,String>> handle(Exception cause) {
        int status = (cause instanceof org.springframework.dao.DataAccessException || cause instanceof org.springframework.transaction.TransactionException) ? 503 :
            cause instanceof ErrorResponse error ? error.getStatusCode().value() : 500;
        return ResponseEntity.status(status).body(Map.of("error", status < 500 ?
            "Request not accepted." : "Service unavailable. Please call (775) 357-9631."));
    }
}
