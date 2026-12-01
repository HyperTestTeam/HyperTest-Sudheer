package com.zaylope.registration.credentials;

import com.zaylope.registration.session.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/applicants/me/password")
public class ApplicantPasswordController {
    private final ApplicantPasswordService passwords;
    private final ApplicantSessionService sessions;
    public ApplicantPasswordController(ApplicantPasswordService passwords, ApplicantSessionService sessions) {
        this.passwords = passwords; this.sessions = sessions;
    }
    @GetMapping("/status")
    public ApplicantPasswordWriter.Status status(@RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal) {
        return passwords.status(principal);
    }
    @PostMapping
    public ResponseEntity<CreationResponse> create(@RequestAttribute(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE) ApplicantSessionPrincipal principal,
            @RequestBody CreateRequest request, HttpServletResponse response) {
        var result = passwords.create(principal, request.password());
        // Writer's transaction committed before this cookie/success response is issued.
        sessions.issueSessionCookie(response, result.sessionToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(new CreationResponse(true, true, result.eligibleStep()));
    }
    public record CreateRequest(String password) {
        @Override public String toString() { return "CreateRequest[password=REDACTED]"; }
    }
    public record CreationResponse(boolean created, boolean configured, String eligibleStep) {}
    @ExceptionHandler(PasswordCreationException.class)
    public ResponseEntity<ProblemDetail> error(PasswordCreationException error) {
        var problem = ProblemDetail.forStatusAndDetail(error.status(), error.getMessage());
        problem.setProperty("code", error.code());
        return ResponseEntity.status(error.status()).body(problem);
    }
}
