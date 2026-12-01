package com.zaylope.registration.credentials;

import java.text.Normalizer;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.http.HttpStatus;

@Service
public class PasswordLoginService {
    private final PasswordLoginConfiguration.Feature feature;private final PasswordLoginIdentity identity;
    private final ApplicantPasswordCredentialRepository credentials;private final PasswordLoginAbuseGuard abuse;
    private final PasswordLoginWriter writer;private final Argon2PasswordEncoder encoder;private final String dummy;
    private final PasswordLoginDiagnostics diagnostics;
    private final Semaphore work=new Semaphore(2);
    public PasswordLoginService(PasswordLoginConfiguration.Feature feature,PasswordLoginIdentity identity,ApplicantPasswordCredentialRepository credentials,
            PasswordLoginAbuseGuard abuse,PasswordLoginWriter writer,Argon2PasswordEncoder encoder,PasswordLoginDiagnostics diagnostics){
        this.feature=feature;this.identity=identity;this.credentials=credentials;this.abuse=abuse;this.writer=writer;this.encoder=encoder;this.diagnostics=diagnostics;
        dummy=encoder.encode(UUID.randomUUID().toString());
    }
    public PasswordLoginWriter.Result login(String rawIdentifier,String rawPassword,String ip,String previousToken) {
        if(!feature.enabled())throw new PasswordLoginException(HttpStatus.NOT_FOUND,"PASSWORD_LOGIN_DISABLED","Password sign-in is unavailable.",null);
        String identifier=identity.normalize(rawIdentifier);
        abuse.beforeLookup(identifier==null?"invalid":identifier,ip);
        if(!work.tryAcquire())throw new PasswordLoginException(HttpStatus.SERVICE_UNAVAILABLE,"PASSWORD_LOGIN_BUSY","Sign-in is busy. Please retry shortly.",null);
        try {
            var resolution=identity.resolveForLogin(identifier);
            var applicant=resolution.applicant();
            if(applicant.isPresent())abuse.account(applicant.get().getApplicantId());
            var credential=applicant.flatMap(a->credentials.findByApplicantId(a.getApplicantId()));
            var usableCredential=credential.filter(ApplicantPasswordCredential::isUsableForAuthentication);
            String supplied=normalizePassword(rawPassword);
            String encoded=usableCredential.map(ApplicantPasswordCredential::encodedForVerification).orElse(dummy);
            boolean matched;
            boolean encoderFailure=false;
            try {matched=encoder.matches(supplied==null?"invalid":supplied,encoded);}
            catch(IllegalArgumentException corrupt){encoderFailure=true;encoder.matches("invalid",dummy);matched=false;}
            if(supplied==null||!matched||applicant.isEmpty()||usableCredential.isEmpty()) {
                var reason=encoderFailure||credential.isPresent()&&usableCredential.isEmpty()
                        ?PasswordLoginDiagnostics.Reason.ENCODER_ERROR
                        :applicant.isEmpty()?resolution.failureReason()
                        :credential.isEmpty()?PasswordLoginDiagnostics.Reason.CREDENTIAL_NOT_FOUND
                        :PasswordLoginDiagnostics.Reason.PASSWORD_MISMATCH;
                diagnostics.record(reason);
                applicant.ifPresent(a->writer.failed(a.getApplicantId()));throw PasswordLoginException.invalid();
            }
            try {return writer.finish(applicant.get().getApplicantId(),identifier,encoded,usableCredential.get().versionForVerification(),previousToken);}
            catch(PasswordLoginException rejected){
                diagnostics.record("ACCOUNT_RESTRICTED".equals(rejected.code)
                        ?PasswordLoginDiagnostics.Reason.ACCOUNT_RESTRICTED
                        :PasswordLoginDiagnostics.Reason.SESSION_CREATION_FAILED);
                writer.failed(applicant.get().getApplicantId());throw rejected;
            } catch(RuntimeException failure) {
                diagnostics.record(PasswordLoginDiagnostics.Reason.SESSION_CREATION_FAILED);
                throw failure;
            }
        } finally {work.release();}
    }
    static String normalizePassword(String raw) {
        if(raw==null||raw.length()>1024)return null;
        for(int i=0;i<raw.length();i++){
            char c=raw.charAt(i);
            if(Character.isHighSurrogate(c)){if(++i>=raw.length()||!Character.isLowSurrogate(raw.charAt(i)))return null;}
            else if(Character.isLowSurrogate(c))return null;
        }
        String value=Normalizer.normalize(raw,Normalizer.Form.NFC);
        // Login verification must accept existing credentials without imposing new-password creation length rules.
        if(value.isEmpty()||value.isBlank()||value.codePoints().anyMatch(c->Character.isISOControl(c)||(c>=0xd800&&c<=0xdfff)))return null;
        return value;
    }
}
