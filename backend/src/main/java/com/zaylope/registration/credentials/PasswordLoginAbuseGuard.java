package com.zaylope.registration.credentials;

import com.zaylope.registration.verification.ApplicantOtpHasher;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.http.HttpStatus;

/** Reuses durable pseudonymous budget storage with disjoint password-login namespaces. */
@Service
public class PasswordLoginAbuseGuard {
    private final JdbcTemplate jdbc; private final ApplicantOtpHasher hasher; private final Clock clock;
    private final Duration window, baseCooldown, maxCooldown;
    private final int identifierLimit, accountLimit, ipLimit, maxEscalationLevel;
    public PasswordLoginAbuseGuard(JdbcTemplate jdbc,ApplicantOtpHasher hasher,Clock clock) {
        this(jdbc,hasher,clock,Duration.ofMinutes(15),5,5,30,Duration.ofMinutes(15),Duration.ofHours(1));
    }
    @Autowired
    public PasswordLoginAbuseGuard(JdbcTemplate jdbc,ApplicantOtpHasher hasher,Clock clock,
            @Value("${app.password-login.window:PT15M}") Duration window,
            @Value("${app.password-login.identifier-limit:5}") int identifierLimit,
            @Value("${app.password-login.account-limit:5}") int accountLimit,
            @Value("${app.password-login.ip-limit:30}") int ipLimit,
            @Value("${app.password-login.base-cooldown:PT15M}") Duration baseCooldown,
            @Value("${app.password-login.max-cooldown:PT1H}") Duration maxCooldown) {
        if (window.isZero() || window.isNegative() || identifierLimit < 5 || identifierLimit > 100000
                || accountLimit < 5 || accountLimit > 100000 || ipLimit < 5 || ipLimit > 100000
                || baseCooldown.isZero() || baseCooldown.isNegative() || maxCooldown.compareTo(baseCooldown) < 0) {
            throw new IllegalArgumentException("Invalid password login throttling configuration.");
        }
        this.jdbc=jdbc; this.hasher=hasher; this.clock=clock; this.window=window; this.identifierLimit=identifierLimit;
        this.accountLimit=accountLimit; this.ipLimit=ipLimit; this.baseCooldown=baseCooldown; this.maxCooldown=maxCooldown;
        int levels=1; Duration delay=baseCooldown;
        while(delay.compareTo(maxCooldown)<0 && levels<30){delay=delay.multipliedBy(2);levels++;}
        this.maxEscalationLevel=levels;
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,noRollbackFor=PasswordLoginException.class)
    public void beforeLookup(String normalized,String ip) {check(Map.of("ip:"+ip,ipLimit,"identifier:"+normalized,identifierLimit));}
    @Transactional(propagation=Propagation.REQUIRES_NEW,noRollbackFor=PasswordLoginException.class)
    public void account(long applicantId) {check(Map.of("account:"+applicantId,accountLimit));}
    @Transactional(propagation=Propagation.REQUIRES_NEW,noRollbackFor=PasswordLoginException.class)
    public void credentialOperation(String operation,long applicantId,String ip) {
        if(!Set.of("RESET_ACCOUNT","CHANGE_PASSWORD","RESET_CONFIRM").contains(operation))throw new IllegalArgumentException("Unknown credential operation");
        var scopes=new HashMap<String,Integer>();
        if(applicantId>0)scopes.put(operation+":account:"+applicantId,5);
        if(ip!=null)scopes.put(operation+":ip:"+ip,30);
        check(scopes);
    }
    private void check(Map<String,Integer> scopes) {
        Instant now=clock.instant(),retry=null;
        var keys=new TreeMap<String,Integer>();scopes.forEach((key,max)->keys.put(hasher.fingerprint("PASSWORD_LOGIN:"+key),max));
        for(var entry:keys.entrySet()) {
            // Acquire an exclusive record lock immediately; INSERT IGNORE's shared duplicate lock
            // can deadlock when concurrent callers both upgrade it with SELECT FOR UPDATE.
            String key=entry.getKey();jdbc.update("INSERT INTO otp_abuse_limits (bucket_hash,window_started_at,request_count) VALUES (?,?,0) ON DUPLICATE KEY UPDATE bucket_hash=bucket_hash",key,Timestamp.from(now));
            var bucket=jdbc.queryForMap("SELECT window_started_at,request_count FROM otp_abuse_limits WHERE bucket_hash=? FOR UPDATE",key);
            Instant start=((Timestamp)bucket.get("window_started_at")).toInstant();int count=((Number)bucket.get("request_count")).intValue();
            int limit=entry.getValue();
            if(count>limit){
                Duration cooldown=cooldownFor(count-limit);
                if(now.isBefore(start.plus(cooldown))){
                    int nextCount=Math.min(limit+maxEscalationLevel,count+1);
                    start=now;
                    Instant deadline=start.plus(cooldownFor(nextCount-limit));
                    jdbc.update("UPDATE otp_abuse_limits SET window_started_at=?,request_count=? WHERE bucket_hash=?",Timestamp.from(start),nextCount,key);
                    if(retry==null||deadline.isAfter(retry))retry=deadline;
                    continue;
                }
                start=now;count=0;
            } else if(count>=limit){
                start=now;count=limit+1;
                Instant deadline=start.plus(baseCooldown);
                jdbc.update("UPDATE otp_abuse_limits SET window_started_at=?,request_count=? WHERE bucket_hash=?",Timestamp.from(start),count,key);
                if(retry==null||deadline.isAfter(retry))retry=deadline;
                continue;
            } else if(!now.isBefore(start.plus(window))){start=now;count=0;}
            jdbc.update("UPDATE otp_abuse_limits SET window_started_at=?,request_count=? WHERE bucket_hash=?",Timestamp.from(start),count+1,key);
        }
        if(retry!=null)throw new PasswordLoginException(HttpStatus.TOO_MANY_REQUESTS,"PASSWORD_LOGIN_THROTTLED","Too many sign-in attempts. Try again later or use a verification code.",retry);
    }
    private Duration cooldownFor(int escalation) {
        Duration delay=baseCooldown;
        for(int level=1;level<Math.min(escalation,maxEscalationLevel) && delay.compareTo(maxCooldown)<0;level++) {
            delay=delay.multipliedBy(2);
        }
        return delay.compareTo(maxCooldown)>0?maxCooldown:delay;
    }
}
