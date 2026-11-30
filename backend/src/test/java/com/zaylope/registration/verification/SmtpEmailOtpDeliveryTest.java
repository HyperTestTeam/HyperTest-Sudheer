package com.zaylope.registration.verification;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
class SmtpEmailOtpDeliveryTest {
    @Test void missingProviderConfigurationIsReportedWithoutCallingSmtp() {
        JavaMailSender sender=mock(JavaMailSender.class);
        var delivery=new SmtpEmailOtpDelivery(sender,"",false);

        var failure=assertThrows(VerificationDeliveryUnavailableException.class,
                ()->delivery.sendCode("applicant@example.test","001234"));

        assertEquals(VerificationDeliveryUnavailableException.Reason.NOT_CONFIGURED,failure.reason());
        verifyNoInteractions(sender);
    }

    @Test void smtpAuthenticationRejectionIsDistinctFromTemporaryFailure() {
        JavaMailSender sender=mock(JavaMailSender.class);
        doThrow(new MailAuthenticationException("Provider detail must not escape"))
                .when(sender).send(any(SimpleMailMessage.class));

        var failure=assertThrows(VerificationDeliveryUnavailableException.class,
                ()->new SmtpEmailOtpDelivery(sender,"verification@example.test")
                        .sendCode("applicant@example.test","001234"));

        assertEquals(VerificationDeliveryUnavailableException.Reason.PROVIDER_REJECTED,failure.reason());
        assertNull(failure.getCause());
        assertNull(failure.getMessage());
    }

    @Test void providerFailureHasNoSensitiveErrorDetail() {
        JavaMailSender sender=mock(JavaMailSender.class);
        doThrow(new MailSendException("Provider detail must not escape")).when(sender).send(any(SimpleMailMessage.class));
        var adapter=new SmtpEmailOtpDelivery(sender,"verification@example.test");
        var failure=assertThrows(VerificationDeliveryUnavailableException.class,()->adapter.sendCode("applicant@example.test","001234"));
        assertEquals(VerificationDeliveryUnavailableException.Reason.TEMPORARY_UNAVAILABLE,failure.reason());
        assertNull(failure.getCause());assertNull(failure.getMessage());
    }
}
