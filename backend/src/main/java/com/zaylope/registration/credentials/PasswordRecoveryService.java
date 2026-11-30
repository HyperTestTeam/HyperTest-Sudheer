package com.zaylope.registration.credentials;

import com.zaylope.registration.auth.ApplicantAuthChallengeService;
import com.zaylope.registration.session.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.http.HttpStatus;

@Service
public class PasswordRecoveryService {
    private final PasswordRecoveryConfiguration.Feature feature;private final ApplicantAuthChallengeService otp;
    private final PasswordRecoveryWriter writer;private final ApplicantPasswordWriter status;
    private final ApplicantPasswordCredentialRepository credentials;private final PasswordLoginAbuseGuard abuse;
    private final ApplicantPasswordPolicy policy;private final PasswordBreachChecker breaches;private final Argon2PasswordEncoder encoder;
    private final Semaphore work=new Semaphore(2);
    public PasswordRecoveryService(PasswordRecoveryConfiguration.Feature feature,ApplicantAuthChallengeService otp,PasswordRecoveryWriter writer,
            ApplicantPasswordWriter status,ApplicantPasswordCredentialRepository credentials,PasswordLoginAbuseGuard abuse,
            ApplicantPasswordPolicy policy,PasswordBreachChecker breaches,Argon2PasswordEncoder encoder){
        this.feature=feature;this.otp=otp;this.writer=writer;this.status=status;this.credentials=credentials;this.abuse=abuse;this.policy=policy;this.breaches=breaches;this.encoder=encoder;
    }
    public ApplicantAuthChallengeService.LoginOtpRequestResult request(String identifier){enabled();return otp.requestPasswordResetOtp(identifier);}
    public PasswordRecoveryWriter.Authorization verify(String issuance,String identifier,String code){enabled();return writer.authorize(issuance,identifier,code);}
    public PasswordRecoveryWriter.ResetState state(String token){enabled();return writer.resetState(token);}
    public void reset(String token,String password,String ip){
        enabled();abuse.credentialOperation("RESET_CONFIRM",0,ip);writer.resetState(token);acquire();
        try{String normalized=policy.normalizeAndValidate(password);breaches.requireUncompromised(normalized);writer.reset(token,encoder.encode(normalized));}finally{work.release();}
    }
    public PasswordRecoveryWriter.Changed change(ApplicantSessionPrincipal principal,String current,String password,String confirmation,String ip){
        enabled();var state=status.status(principal);
        if(!state.configured())throw new PasswordCreationException(HttpStatus.CONFLICT,"PASSWORD_NOT_CONFIGURED","Create your first password using secure password setup.");
        if(!state.recentAuthentication())throw new PasswordCreationException(HttpStatus.PRECONDITION_REQUIRED,"RECENT_AUTHENTICATION_REQUIRED","Sign in again using OTP or Google before changing your password.");
        if("RESTRICTED".equals(state.eligibleStep()))throw new PasswordCreationException(HttpStatus.FORBIDDEN,"ACCOUNT_RESTRICTED","This account is restricted.");
        abuse.credentialOperation("CHANGE_PASSWORD",principal.applicantId(),ip);acquire();
        try{
            var credential=credentials.findByApplicantId(principal.applicantId()).orElseThrow(PasswordRecoveryWriter::invalid);
            String previous=PasswordLoginService.normalizePassword(current);
            if(!encoder.matches(previous==null?"invalid":previous,credential.encodedForVerification())||previous==null)
                throw new PasswordCreationException(HttpStatus.BAD_REQUEST,"CURRENT_PASSWORD_INVALID","The current password could not be verified.");
            String normalized=policy.normalizeAndValidate(password);
            if(confirmation==null||confirmation.isEmpty())throw confirmationMismatch();
            String normalizedConfirmation=policy.normalizeAndValidate(confirmation);
            if(!MessageDigest.isEqual(normalized.getBytes(StandardCharsets.UTF_8),normalizedConfirmation.getBytes(StandardCharsets.UTF_8)))
                throw confirmationMismatch();
            if(encoder.matches(normalized,credential.encodedForVerification()))throw new PasswordCreationException(HttpStatus.BAD_REQUEST,"PASSWORD_REUSE","Choose a different password from your current password.");
            breaches.requireUncompromised(normalized);
            return writer.change(principal,credential.encodedForVerification(),credential.versionForVerification(),encoder.encode(normalized));
        }finally{work.release();}
    }
    private PasswordCreationException confirmationMismatch(){
        return new PasswordCreationException(HttpStatus.BAD_REQUEST,"PASSWORD_CONFIRMATION_MISMATCH","Enter the same new password in both fields.");
    }
    private void acquire(){if(!work.tryAcquire())throw new PasswordCreationException(HttpStatus.TOO_MANY_REQUESTS,"PASSWORD_CREATION_BUSY","Password service is busy. Retry shortly.");}
    private void enabled(){if(!feature.enabled())throw new PasswordCreationException(HttpStatus.NOT_FOUND,"PASSWORD_RECOVERY_DISABLED","Password recovery is unavailable.");}
}
