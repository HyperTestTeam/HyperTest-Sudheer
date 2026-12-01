package com.zaylope.registration.credentials;

import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.InitializingBean;

@Configuration
public class PasswordRecoveryConfiguration {
    public record Feature(boolean enabled) {}
    @Bean Feature passwordRecoveryFeature(@Value("${app.password-recovery.enabled:false}") boolean enabled){return new Feature(enabled);}
    @Bean InitializingBean validatePasswordRecoveryRelease(Feature feature,PasswordLoginConfiguration.Feature login,
            PasswordCreationConfiguration.PasswordCreationFeature creation){
        return ()->{
            if(feature.enabled()&&(!login.enabled()||!creation.enabled()))
                throw new IllegalStateException("Password recovery requires password login and creation to be enabled together.");
        };
    }
}
