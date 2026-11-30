package com.zaylope.registration.credentials;

import com.zaylope.registration.session.ApplicantSessionService;
import jakarta.servlet.http.*;
import java.time.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/password")
public class PasswordLoginController {
    private final PasswordLoginService service;private final ApplicantSessionService sessions;private final Clock clock;
    public PasswordLoginController(PasswordLoginService service,ApplicantSessionService sessions,Clock clock){this.service=service;this.sessions=sessions;this.clock=clock;}
    @PostMapping("/login")
    public Response login(@RequestBody Request body,HttpServletRequest request,HttpServletResponse response){
        var timing=com.zaylope.registration.auth.LoginOtpResponseTiming.start();
        try {
        var result=service.login(body.identifier(),body.password(),request.getRemoteAddr(),sessions.extractApplicantToken(request));
        sessions.issueSessionCookie(response,result.token());sessions.clearOnboardingCookie(response);
        return new Response(true,"AUTHENTICATED",result.eligibleStep());
        } catch(PasswordLoginException failure) {
            // A real/dummy Argon2 check is supplemented by the established public-response floor.
            // Do not hold a DB transaction, hash-work slot or applicant lock during this wait.
            if(failure.status==HttpStatus.UNAUTHORIZED)timing.awaitDeadline();
            throw failure;
        }
    }
    @ExceptionHandler(PasswordLoginException.class)
    ResponseEntity<ProblemDetail> error(PasswordLoginException error){
        var problem=ProblemDetail.forStatusAndDetail(error.status,error.getMessage());problem.setProperty("code",error.code);
        var builder=ResponseEntity.status(error.status);
        if(error.retryAt!=null){long seconds=Math.max(1,(Duration.between(clock.instant(),error.retryAt).toMillis()+999)/1000);builder.header("Retry-After",Long.toString(seconds));problem.setProperty("serverTime",clock.instant());problem.setProperty("retryAvailableAt",error.retryAt);}
        return builder.body(problem);
    }
    public record Request(String identifier,String password){@Override public String toString(){return "PasswordLoginRequest[REDACTED]";}}
    public record Response(boolean authenticated,String sessionScope,String eligibleStep){}
}
