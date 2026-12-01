package com.zaylope.registration.credentials;

public interface PasswordBreachChecker {
    void requireUncompromised(String normalizedPassword);
}
