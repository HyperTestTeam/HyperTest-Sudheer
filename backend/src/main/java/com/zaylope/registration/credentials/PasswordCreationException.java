package com.zaylope.registration.credentials;

import org.springframework.http.HttpStatus;

public class PasswordCreationException extends RuntimeException {
    private final String code;
    private final HttpStatus status;
    public PasswordCreationException(HttpStatus status, String code, String safeMessage) {
        super(safeMessage); this.status = status; this.code = code;
    }
    public String code() { return code; }
    public HttpStatus status() { return status; }
}
