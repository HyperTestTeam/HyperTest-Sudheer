package com.zaylope.registration.affiliate;

import com.zaylope.registration.session.ApplicantSessionPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DailyPromotionControllerTest {
    final DailyPromotionService service = mock(DailyPromotionService.class);
    final org.springframework.test.web.servlet.MockMvc mvc = MockMvcBuilders
        .standaloneSetup(new DailyPromotionController(service)).build();
    static final String ROOT = "/api/v1/applicants/me/promotions/daily";

    @Test void identityComesFromSessionAndNotRequestBody() throws Exception {
        when(service.claim(42)).thenReturn(new DailyPromotionService.Claim(false, null, java.time.LocalDate.parse("2026-11-28")));
        mvc.perform(post(ROOT + "/claim").requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,
            new ApplicantSessionPrincipal(42)).contentType("application/json").content("{\"applicantId\":99}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.eligible").value(false));
        verify(service).claim(42); verify(service, never()).claim(99);
    }
    @Test void invalidTokenAndMissingDateAreRejectedBeforeService() throws Exception {
        for (String body : new String[]{"{}", "{\"day\":\"2026-11-28\",\"token\":\"bad\"}",
                "{\"day\":\"not-a-date\",\"token\":\"bad\"}"}) {
            mvc.perform(post(ROOT + "/authorize").requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,
                new ApplicantSessionPrincipal(42)).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        }
        verify(service, never()).authorize(anyLong(), any());
    }
    @Test void impressionIsSessionOwnedAndHasNoSensitiveResponse() throws Exception {
        mvc.perform(post(ROOT + "/displayed").requestAttr(ApplicantSessionPrincipal.REQUEST_ATTRIBUTE,
            new ApplicantSessionPrincipal(42)).contentType("application/json").content(
                "{\"day\":\"2026-11-28\",\"token\":\"00000000-0000-0000-0000-000000000000\"}"))
            .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(service).acknowledge(eq(42L), any());
    }
}
