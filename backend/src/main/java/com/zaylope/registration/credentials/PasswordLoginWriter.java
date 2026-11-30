package com.zaylope.registration.credentials;

import com.zaylope.registration.applicant.*;
import com.zaylope.registration.affiliate.*;
import com.zaylope.registration.payment.PaymentOrderRepository;
import com.zaylope.registration.session.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordLoginWriter {
    private final ApplicantRepository applicants;private final ApplicantPasswordCredentialRepository credentials;
    private final PasswordLoginIdentity identity;private final AffiliateMembershipRepository memberships;
    private final MembershipActivationPolicy policy;private final PaymentOrderRepository orders;
    private final ApplicantSessionService sessions;private final JdbcTemplate jdbc;private final Clock clock;
    public PasswordLoginWriter(ApplicantRepository applicants,ApplicantPasswordCredentialRepository credentials,PasswordLoginIdentity identity,
            AffiliateMembershipRepository memberships,MembershipActivationPolicy policy,PaymentOrderRepository orders,ApplicantSessionService sessions,JdbcTemplate jdbc,Clock clock){
        this.applicants=applicants;this.credentials=credentials;this.identity=identity;this.memberships=memberships;this.policy=policy;this.orders=orders;this.sessions=sessions;this.jdbc=jdbc;this.clock=clock;
    }
    @Transactional
    public Result finish(long id,String identifier,String checkedHash,long checkedVersion,String previousToken) {
        var applicant=applicants.findByIdForUpdate(id).orElseThrow(PasswordLoginException::invalid);
        var current=credentials.findByApplicantId(id).orElseThrow(PasswordLoginException::invalid);
        if(!current.isUsableForAuthentication()||current.versionForVerification()!=checkedVersion||!MessageDigest.isEqual(current.encodedForVerification().getBytes(StandardCharsets.US_ASCII),checkedHash.getBytes(StandardCharsets.US_ASCII))
            ||!identity.trusted(applicant,identifier)||identity.resolve(identifier).filter(a->a.getApplicantId().equals(id)).isEmpty())throw PasswordLoginException.invalid();
        var membership=memberships.findByApplicantId(id);
        if(policy.isAccountRestricted(applicant,membership))throw new PasswordLoginException(org.springframework.http.HttpStatus.FORBIDDEN,
            "ACCOUNT_RESTRICTED","This account is restricted. Contact support for help.",null);
        boolean pending=!applicant.isPaymentPaid()&&orders.findTopByApplicantIdAndStatusOrderByCreatedAtDesc(id,"CREATED").isPresent();
        String destination=policy.resolveDestination(applicant,membership,pending);
        String token=sessions.rotateSession(applicant,ApplicantSessionScope.AUTHENTICATED,previousToken);
        audit(id,"PASSWORD_LOGIN_SUCCEEDED");return new Result(token,destination);
    }
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void failed(long id){audit(id,"PASSWORD_LOGIN_FAILED");}
    private void audit(long id,String event){jdbc.update("INSERT INTO applicant_security_events (event_id,applicant_id,event_type,occurred_at) VALUES (?,?,?,?)",UUID.randomUUID().toString(),id,event,Timestamp.from(clock.instant()));}
    public record Result(String token,String eligibleStep){@Override public String toString(){return "PasswordLoginResult[REDACTED]";}}
}
