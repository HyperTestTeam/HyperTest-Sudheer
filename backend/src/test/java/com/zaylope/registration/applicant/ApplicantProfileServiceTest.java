package com.zaylope.registration.applicant;

import com.zaylope.registration.common.exception.InvalidRegistrationInputException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ApplicantProfileServiceTest {

	private final ApplicantRepository applicantRepository = mock(ApplicantRepository.class);
	private final ApplicantProfileService service = new ApplicantProfileService(applicantRepository);

	@Test
	void updatesOnlyTheSessionOwnedApplicantsNameAndNormalizesWhitespace() {
		Applicant applicant = mock(Applicant.class);
		when(applicantRepository.findByIdForUpdate(29L)).thenReturn(Optional.of(applicant));
		when(applicantRepository.saveAndFlush(applicant)).thenReturn(applicant);
		when(applicant.getFullName()).thenReturn("Arjun K Nair");
		when(applicant.getMobileNumber()).thenReturn("+919876543210");
		when(applicant.getEmail()).thenReturn("arjun@example.test");
		when(applicant.isMobileVerified()).thenReturn(true);
		when(applicant.isTrustedEmailVerified()).thenReturn(false);

		ApplicantProfileResponse response = service.updateFullName(29L, "  Arjun   K Nair  ");

		verify(applicantRepository).findByIdForUpdate(29L);
		verify(applicant).updateFullName("Arjun K Nair");
		verify(applicantRepository).saveAndFlush(applicant);
		assertEquals("Arjun K Nair", response.fullName());
		assertEquals("+919876543210", response.mobileNumber());
		assertEquals("arjun@example.test", response.emailAddress());
		assertEquals(true, response.mobileVerified());
		assertEquals(false, response.emailVerified());
	}

	@Test
	void rejectsInvalidNamesBeforeSaving() {
		when(applicantRepository.findByIdForUpdate(29L))
				.thenReturn(Optional.of(mock(Applicant.class)));

		assertThrows(InvalidRegistrationInputException.class, () -> service.updateFullName(29L, "Invalid 123"));

		verify(applicantRepository).findByIdForUpdate(29L);
		verifyNoMoreInteractions(applicantRepository);
	}
}
