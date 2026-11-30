package com.zaylope.registration.applicant;

public record ApplicantProfileResponse(
		String fullName,
		String mobileNumber,
		String emailAddress,
		boolean mobileVerified,
		boolean emailVerified) {

	@Override
	public String toString() {
		return "ApplicantProfileResponse[REDACTED]";
	}
}
