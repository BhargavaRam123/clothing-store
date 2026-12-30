package com.clothingstore.shared;

import java.util.TreeMap;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Adds the invalid fields to the problem document, but never the rejected values. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ValidationErrors {

    @ExceptionHandler
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ProblemDetail handle(MethodArgumentNotValidException e) {
        var errors = new TreeMap<String, String>();
        e.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        var problem = e.getBody();
        problem.setProperty("errors", errors);
        return problem;
    }
}
