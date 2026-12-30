package com.clothingstore.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class EmailAlreadyUsedException extends ErrorResponseException {

    private static final long serialVersionUID = 1L;

    EmailAlreadyUsedException(Throwable cause) {
        super(HttpStatus.CONFLICT, cause);
        setTitle("Email already used");
        setDetail("An account with this email already exists.");
    }
}
