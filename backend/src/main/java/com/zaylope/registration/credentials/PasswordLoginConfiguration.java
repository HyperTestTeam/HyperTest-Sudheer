package com.zaylope.registration.credentials;

import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.InitializingBean;

@Configuration
public class PasswordLoginConfiguration {
    public record Feature(boolean enabled) {}
    @Bean Feature passwordLoginFeature(@Value("${app.password-login.enabled:false}") boolean enabled) { return new Feature(enabled); }
    @Bean InitializingBean validatePasswordLoginRelease(
            Feature feature,
            PasswordCreationConfiguration.PasswordCreationFeature creation,
            PasswordRecoveryConfiguration.Feature recovery) {
        return () -> {
            if(feature.enabled() && (!creation.enabled() || !recovery.enabled()))
                throw new IllegalStateException("Password login requires password creation and recovery to be enabled together.");
        };
    }
}
