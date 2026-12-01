package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.auth.*;
import com.zaylope.registration.session.*;
import com.zaylope.registration.verification.*;
import com.zaylope.registration.common.exception.InvalidAuthChallengeException;
import java.security.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class PasswordRecoveryWriter {
    private static final ApplicantAuthChallenge.Purpose GRANT=ApplicantAuthChallenge.Purpose.PASSWORD_RESET_AUTH;
    private final ApplicantAuthChallengeService otp;private final ApplicantAuthChallengeRepository challenges;
    private final ApplicantRepository applicants;private final ApplicantPasswordCredentialRepository credentials;
    private final ApplicantPasswordWriter status;private final ApplicantAccessSessionRepository sessionRows;
    private final ApplicantSessionService sessions;private final ApplicantOtpHasher hasher;
    private final JdbcTemplate jdbc;private final ApplicationEventPublisher events;private final Clock clock;
    public PasswordRecoveryWriter(ApplicantAuthChallengeService otp,ApplicantAuthChallengeRepository challenges,ApplicantRepository applicants,
            ApplicantPasswordCredentialRepository credentials,ApplicantPasswordWriter status,ApplicantAccessSessionRepository sessionRows,
            ApplicantSessionService sessions,ApplicantOtpHasher hasher,JdbcTemplate jdbc,ApplicationEventPublisher events,Clock clock){
        this.otp=otp;this.challenges=challenges;this.applicants=applicants;this.credentials=credentials;this.status=status;
        this.sessionRows=sessionRows;this.sessions=sessions;this.hasher=hasher;this.jdbc=jdbc;this.events=events;this.clock=clock;
    }
    @Transactional(noRollbackFor={InvalidAuthChallengeException.class,OtpAttemptLimitExceededException.class})
    public Authorization authorize(String issuance,String identifier,String code){
        var applicant=otp.verifyPasswordResetOtp(issuance,identifier,code);
        var credential=credentials.findByApplicantId(applicant.getApplicantId()).orElseThrow(PasswordRecoveryWriter::invalid);
        byte[] random=new byte[32];new SecureRandom().nextBytes(random);
        String authorizationIssuance=UUID.randomUUID().toString();
        String token=authorizationIssuance+"."+Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        var channel=identifier.contains("@")?ApplicantVerificationChannel.EMAIL:ApplicantVerificationChannel.MOBILE;
        String binding=binding(applicant,credential,channel);Instant now=clock.instant();
        var grant=challenges.findByApplicantAndPurposeForUpdate(applicant.getApplicantId(),GRANT).orElse(null);
        if(grant==null)grant=new ApplicantAuthChallenge(applicant,GRANT,channel,binding,tokenHash(token),authorizationIssuance,now,now.plusSeconds(300),now);
        else {
            // Reuse the single owner/purpose row; channel may change following a new trusted proof.
            grant.replaceResetAuthorization(channel,tokenHash(token),binding,authorizationIssuance,now);
        }
        challenges.saveAndFlush(grant);audit(applicant.getApplicantId(),"PASSWORD_RESET_AUTHORIZED");
        return new Authorization(token,now.plusSeconds(300));
    }
    @Transactional
    public ResetState resetState(String token){var grant=findGrant(token,true);return new ResetState(true,clock.instant(),grant.getExpiresAt());}
    @Transactional
    public void reset(String token,String encoded){
        var grant=findGrant(token,true);var applicant=grant.getApplicant();
        var credential=credentials.findByApplicantId(applicant.getApplicantId()).orElseThrow(PasswordRecoveryWriter::invalid);
        credential.replacePassword(encoded,clock.instant());credentials.saveAndFlush(credential);
        invalidateAuthorizations(applicant.getApplicantId());sessions.revokeAll(applicant.getApplicantId());
        audit(applicant.getApplicantId(),"PASSWORD_RESET");notice(applicant.getApplicantId());
    }
    @Transactional
    public Changed change(ApplicantSessionPrincipal principal,String checkedHash,long checkedVersion,String encoded){
        if(principal==null||principal.sessionScope()!=ApplicantSessionScope.AUTHENTICATED||principal.sessionToken()==null||principal.sessionToken().length()!=43)throw invalid();
        applicants.findByIdForUpdate(principal.applicantId()).orElseThrow(PasswordRecoveryWriter::invalid);
        sessionRows.findByTokenHashForUpdate(ApplicantSessionService.hashToken(principal.sessionToken())).orElseThrow(PasswordRecoveryWriter::invalid);
        var state=status.status(principal);
        if(!state.recentAuthentication())throw new PasswordCreationException(HttpStatus.PRECONDITION_REQUIRED,"RECENT_AUTHENTICATION_REQUIRED","Sign in again before changing your password.");
        if("RESTRICTED".equals(state.eligibleStep()))throw invalid();
        var credential=credentials.findByApplicantId(principal.applicantId()).orElseThrow(PasswordRecoveryWriter::invalid);
        if(credential.versionForVerification()!=checkedVersion||!MessageDigest.isEqual(credential.encodedForVerification().getBytes(StandardCharsets.US_ASCII),checkedHash.getBytes(StandardCharsets.US_ASCII)))throw invalid();
        credential.replacePassword(encoded,clock.instant());credentials.saveAndFlush(credential);
        invalidateAuthorizations(principal.applicantId());sessions.revokeAll(principal.applicantId());
        audit(principal.applicantId(),"PASSWORD_CHANGED");notice(principal.applicantId());
        return new Changed(state.eligibleStep());
    }
    private ApplicantAuthChallenge findGrant(String token,boolean lock){
        String hash=tokenHash(token);String issuance=token.substring(0,36);
        long id=challenges.findApplicantIdByIssuanceId(issuance).orElseThrow(PasswordRecoveryWriter::invalid);
        var applicant=(lock?applicants.findByIdForUpdate(id):applicants.findById(id)).orElseThrow(PasswordRecoveryWriter::invalid);
        // Status and writes both follow applicant -> authorization lock order.
        var grant=challenges.findByApplicantAndPurposeForUpdate(id,GRANT).orElseThrow(PasswordRecoveryWriter::invalid);
        var credential=credentials.findByApplicantId(id).orElseThrow(PasswordRecoveryWriter::invalid);
        if(!issuance.equals(grant.getIssuanceId())||grant.isConsumed()||grant.isExpiredAt(clock.instant())||!"ACTIVE".equals(grant.getStatus())
            ||!MessageDigest.isEqual(hash.getBytes(StandardCharsets.US_ASCII),grant.getCodeHash().getBytes(StandardCharsets.US_ASCII))
            ||!binding(applicant,credential,grant.getChannel()).equals(grant.getDestinationHash()))throw invalid();
        return grant;
    }
    private String binding(Applicant a,ApplicantPasswordCredential credential,ApplicantVerificationChannel channel){
        if(channel==ApplicantVerificationChannel.EMAIL?!a.isTrustedEmailVerified():!a.isMobileVerified())throw invalid();
        return hasher.fingerprint("PASSWORD_RESET_BINDING:"+a.getApplicantId()+":"+credential.versionForVerification()+":"+channel+":"+(channel==ApplicantVerificationChannel.EMAIL?a.getEmail():a.getMobileNumber()));
    }
    private String tokenHash(String token){if(token==null||!token.matches("[a-f0-9-]{36}\\.[A-Za-z0-9_-]{43}"))throw invalid();return hasher.fingerprint("PASSWORD_RESET_TOKEN:"+token);}
    private void invalidateAuthorizations(long id){
        for(var purpose:List.of(GRANT,ApplicantAuthChallenge.Purpose.PASSWORD_RESET))challenges.findByApplicantAndPurposeForUpdate(id,purpose).ifPresent(c->{c.invalidate(clock.instant());challenges.save(c);});
    }
    private void notice(long id){audit(id,"PASSWORD_NOTICE_PENDING");events.publishEvent(new PasswordSecurityEvent(id));}
    private void audit(long id,String event){jdbc.update("INSERT INTO applicant_security_events (event_id,applicant_id,event_type,occurred_at) VALUES (?,?,?,?)",UUID.randomUUID().toString(),id,event,Timestamp.from(clock.instant()));}
    static PasswordCreationException invalid(){return new PasswordCreationException(HttpStatus.UNAUTHORIZED,"RESET_AUTHORIZATION_INVALID","Recovery authorization is missing, expired or no longer valid. Start recovery again.");}
    public record Authorization(String token,Instant expiresAt){@Override public String toString(){return "ResetAuthorization[REDACTED]";}}
    public record ResetState(boolean authorized,Instant serverTime,Instant expiresAt){}
    public record Changed(String eligibleStep){}
}
