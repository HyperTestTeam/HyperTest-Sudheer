package com.zaylope.registration.credentials;

import com.zaylope.registration.session.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApplicantPasswordControllerTest {
    @Test void databaseOutageReturnsSafeUnavailableResponseWithoutSuccess() throws Exception {
        var unavailable = new org.springframework.dao.DataAccessResourceFailureException("Synthetic connection failure");
        when(service.status(any())).thenThrow(unavailable);
        var withAdvice = MockMvcBuilders.standaloneSetup(new ApplicantPasswordController(service,sessions))
            .setControllerAdvice(new com.zaylope.registration.common.exception.GlobalExceptionHandler()).build();
        withAdvice.perform(get(root+"/status").requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,principal))
            .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("DATABASE_UNAVAILABLE"))
            .andExpect(jsonPath("$.configured").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        verifyNoInteractions(sessions);
    }
    final ApplicantPasswordService service=mock(ApplicantPasswordService.class);
    final ApplicantSessionService sessions=mock(ApplicantSessionService.class);
    final org.springframework.test.web.servlet.MockMvc mvc=MockMvcBuilders.standaloneSetup(new ApplicantPasswordController(service,sessions)).build();
    final ApplicantSessionPrincipal principal=new ApplicantSessionPrincipal(42,ApplicantSessionScope.AUTHENTICATED,"a".repeat(43));
    final String root="/api/v1/applicants/me/password";
    @Test void ownershipComesFromSessionAndResponseNeverContainsHashOrToken() throws Exception {
        when(service.create(principal,"fixture unique phrase")).thenReturn(new ApplicantPasswordWriter.Created(principal.sessionToken(),"PAYMENT"));
        mvc.perform(post(root).requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,principal).contentType("application/json")
            .content("{\"password\":\"fixture unique phrase\",\"applicantId\":99}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.created").value(true))
            .andExpect(jsonPath("$.eligibleStep").value("PAYMENT")).andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.sessionToken").doesNotExist());
        verify(service).create(principal,"fixture unique phrase"); verify(sessions).issueSessionCookie(any(),eq(principal.sessionToken()));
    }
    @Test void missingPrincipalCannotInvokeService() throws Exception {
        mvc.perform(get(root+"/status")).andExpect(status().isBadRequest());
        verifyNoInteractions(service,sessions);
    }
    @Test void failureDoesNotIssueCookieOrSuccess() throws Exception {
        when(service.create(any(),any())).thenThrow(new PasswordCreationException(HttpStatus.PRECONDITION_REQUIRED,"RECENT_AUTHENTICATION_REQUIRED","Sign in again."));
        mvc.perform(post(root).requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,principal).contentType("application/json")
            .content("{\"password\":\"fixture unique phrase\"}"))
            .andExpect(status().isPreconditionRequired()).andExpect(jsonPath("$.code").value("RECENT_AUTHENTICATION_REQUIRED"))
            .andExpect(jsonPath("$.created").doesNotExist());
        verifyNoInteractions(sessions);
    }
    @Test void statusIsPrivateSessionOwnedAndContainsOnlyConfigurationMetadata() throws Exception {
        when(service.status(principal)).thenReturn(new ApplicantPasswordWriter.Status(false,true,Instant.now(),Instant.now().plusSeconds(300),"DASHBOARD"));
        mvc.perform(get(root+"/status").requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,principal))
            .andExpect(status().isOk()).andExpect(jsonPath("$.configured").value(false)).andExpect(jsonPath("$.recentAuthentication").value(true))
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
        verify(service).status(principal);
    }
}
