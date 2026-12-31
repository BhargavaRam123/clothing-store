package com.clothingstore.catalogue;

import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;

class InvalidImageException extends ErrorResponseException {

    private static final long serialVersionUID = 1L;

    InvalidImageException(String detail) {
        super(HttpStatus.BAD_REQUEST);
        setDetail(detail);
    }
}
