package com.zaylope.registration.credentials;

import com.zaylope.registration.auth.LoginOtpResponseTiming;
import com.zaylope.registration.auth.ApplicantAuthChallengeService;
import com.zaylope.registration.config.ApplicantSessionProperties;
import com.zaylope.registration.session.*;
import jakarta.servlet.http.*;
import java.time.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class PasswordRecoveryController {
    static final String COOKIE="ZAYLOPE_PASSWORD_RESET";
    static final String PATH="/api/v1/auth/password/reset";
    private final PasswordRecoveryService service;private final ApplicantSessionService sessions;
    private final ApplicantSessionProperties properties;
    public PasswordRecoveryController(PasswordRecoveryService service,ApplicantSessionService sessions,ApplicantSessionProperties properties){this.service=service;this.sessions=sessions;this.properties=properties;}
    @PostMapping(PATH+"/request")
    public ApplicantAuthChallengeService.LoginOtpRequestResult request(@RequestBody Request request,HttpServletResponse response){
        var timing=LoginOtpResponseTiming.start();try{clearResetCookie(response);return service.request(request.identifier());}finally{timing.awaitDeadline();}
    }
    @PostMapping(PATH+"/verify")
    public Verified verify(@RequestBody Verify request,HttpServletResponse response){
        var timing=LoginOtpResponseTiming.start();
        try{var result=service.verify(request.challengeId(),request.identifier(),request.code());
            response.addHeader(HttpHeaders.SET_COOKIE,cookie(result.token(),Duration.ofMinutes(5)).toString());return new Verified(true,result.expiresAt());
        }finally{timing.awaitDeadline();}
    }
    @GetMapping(PATH+"/status")
    public PasswordRecoveryWriter.ResetState status(HttpServletRequest request){return service.state(ApplicantSessionService.extractCookie(request,COOKIE));}
    @PostMapping(PATH+"/confirm")
    public Updated reset(@RequestBody Reset request,HttpServletRequest http,HttpServletResponse response){
        service.reset(ApplicantSessionService.extractCookie(http,COOKIE),request.password(),http.getRemoteAddr());
        clearResetCookie(response);sessions.clearSessionCookie(response);sessions.clearOnboardingCookie(response);
        return new Updated(true,null);
    }
    @PostMapping("/api/v1/applicants/me/password/change")
    public Updated change(@RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE)ApplicantSessionPrincipal principal,
            @RequestBody Change request,HttpServletRequest http,HttpServletResponse response){
        var changed=service.change(principal,request.currentPassword(),request.password(),request.confirmPassword(),http.getRemoteAddr());
        sessions.clearSessionCookie(response);sessions.clearOnboardingCookie(response);clearResetCookie(response);
        return new Updated(true,changed.eligibleStep());
    }
    @ExceptionHandler(PasswordCreationException.class)
    ResponseEntity<ProblemDetail> error(PasswordCreationException error){var problem=ProblemDetail.forStatusAndDetail(error.status(),error.getMessage());problem.setProperty("code",error.code());return ResponseEntity.status(error.status()).body(problem);}
    @ExceptionHandler(PasswordLoginException.class)
    ResponseEntity<ProblemDetail> limited(PasswordLoginException error){var problem=ProblemDetail.forStatusAndDetail(error.status,error.getMessage());problem.setProperty("code",error.code);var response=ResponseEntity.status(error.status);
        if(error.retryAt!=null)response.header("Retry-After",Long.toString(Math.max(1,Duration.between(Instant.now(),error.retryAt).toSeconds())));return response.body(problem);}
    private ResponseCookie cookie(String value,Duration age){return ResponseCookie.from(COOKIE,value).httpOnly(true).secure(properties.secureCookie()).sameSite("Strict").path(PATH).maxAge(age).build();}
    private void clearResetCookie(HttpServletResponse response){response.addHeader(HttpHeaders.SET_COOKIE,cookie("",Duration.ZERO).toString());}
    public record Request(String identifier){@Override public String toString(){return "ResetRequest[REDACTED]";}}
    public record Verify(String identifier,String challengeId,String code){@Override public String toString(){return "ResetVerification[REDACTED]";}}
    public record Reset(String password){@Override public String toString(){return "ResetPassword[REDACTED]";}}
    public record Change(String currentPassword,String password,String confirmPassword){@Override public String toString(){return "ChangePassword[REDACTED]";}}
    public record Verified(boolean authorized,Instant expiresAt){}
    public record Updated(boolean updated,String eligibleStep){}
}
