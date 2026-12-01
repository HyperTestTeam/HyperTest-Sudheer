package com.zaylope.registration.credentials;

public record PasswordSecurityEvent(long applicantId) {
    @Override public String toString(){return "PasswordSecurityEvent[REDACTED]";}
}
