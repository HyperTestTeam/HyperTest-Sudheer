package com.zaylope.registration.credentials;

import java.time.Instant;
import org.springframework.http.HttpStatus;

public class PasswordLoginException extends RuntimeException {
    public static final String FAILURE="Unable to sign in with these details. Check your details or continue with a verification code.";
    final HttpStatus status;
    final String code;
    final Instant retryAt;
    public PasswordLoginException(HttpStatus status,String code,String message,Instant retryAt) {
        super(message);this.status=status;this.code=code;this.retryAt=retryAt;
    }
    static PasswordLoginException invalid() {return new PasswordLoginException(HttpStatus.UNAUTHORIZED,"INVALID_CREDENTIALS",FAILURE,null);}
}
