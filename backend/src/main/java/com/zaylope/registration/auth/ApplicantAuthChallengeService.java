package com.zaylope.registration.auth;

import com.zaylope.registration.affiliate.AffiliateMembershipRepository;
import com.zaylope.registration.affiliate.MembershipActivationPolicy;
import com.zaylope.registration.applicant.Applicant;
import com.zaylope.registration.applicant.ApplicantRepository;
import com.zaylope.registration.common.exception.InvalidAuthChallengeException;
import com.zaylope.registration.common.exception.InvalidMobileNumberException;
import com.zaylope.registration.config.VerificationProperties;
import com.zaylope.registration.registration.IndianMobileNumber;
import com.zaylope.registration.session.ApplicantSessionScope;
import com.zaylope.registration.session.ApplicantSessionService;
import com.zaylope.registration.verification.ApplicantContactMasker;
import com.zaylope.registration.verification.ApplicantOtpHasher;
import com.zaylope.registration.verification.ApplicantVerificationChannel;
import com.zaylope.registration.verification.EmailOtpDelivery;
import com.zaylope.registration.verification.MobileOtpDelivery;
import com.zaylope.registration.verification.OtpAbuseGuard;
import com.zaylope.registration.verification.OtpAttemptLimitExceededException;
import com.zaylope.registration.verification.OtpRateLimitException;
import com.zaylope.registration.verification.VerificationDeliveryUnavailableException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class ApplicantAuthChallengeService {

	private static final int OTP_BOUND = 1_000_000;

	private final ApplicantRepository applicantRepository;
	private final AffiliateMembershipRepository membershipRepository;
	private final MembershipActivationPolicy activationPolicy;
	private final ApplicantAuthChallengeRepository challengeRepository;
	private final ApplicationEventPublisher eventPublisher;
	private final VerificationProperties properties;
	private final MobileOtpDelivery mobileDelivery;
	private final EmailOtpDelivery emailDelivery;
	private final ApplicantOtpHasher otpHasher;
	private final OtpAbuseGuard abuseGuard;
	private final ApplicantSessionService sessionService;
	private final Clock clock;
	private final SecureRandom secureRandom = new SecureRandom();
    private com.zaylope.registration.credentials.PasswordLoginIdentity passwordIdentity;
    private com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository passwordCredentials;
    private com.zaylope.registration.credentials.PasswordLoginAbuseGuard passwordAbuse;

    @org.springframework.beans.factory.annotation.Autowired
    public void configurePasswordRecovery(com.zaylope.registration.credentials.PasswordLoginIdentity identity,
            com.zaylope.registration.credentials.ApplicantPasswordCredentialRepository credentials,
            com.zaylope.registration.credentials.PasswordLoginAbuseGuard abuse) {
        passwordIdentity=identity; passwordCredentials=credentials; passwordAbuse=abuse;
    }

    @Transactional
    public LoginOtpRequestResult requestPasswordResetOtp(String rawIdentifier) {
        String identifier=passwordIdentity.normalize(rawIdentifier);
        if(identifier==null) throw new InvalidAuthChallengeException();
        boolean email=identifier.contains("@");
        // Channel capability is independent of account existence. Development sinks cannot promise recovery delivery.
        boolean developmentCapture = email
            ? emailDelivery instanceof com.zaylope.registration.verification.DevelopmentOtpDelivery emailDev && emailDev.isConsoleDisplayEnabled()
            : mobileDelivery instanceof com.zaylope.registration.verification.DevelopmentOtpDelivery mobileDev && mobileDev.isConsoleDisplayEnabled();
        if(!properties.hasOtpHashKey() || (email ? !properties.emailEnabled() || emailDelivery.isMock() && !developmentCapture
                : !properties.mobileEnabled() || mobileDelivery.isMock() && !developmentCapture)) throw new VerificationDeliveryUnavailableException();
        var channel=email?ApplicantVerificationChannel.EMAIL:ApplicantVerificationChannel.MOBILE;
        abuseGuard.check(0,channel,identifier,clientIp(),true);
        Instant now=clock.instant();
        var resolved=passwordIdentity.resolve(identifier);
        if(resolved.isEmpty()) return genericDispatchResponse(UUID.randomUUID().toString(),now);
        var applicant=applicantRepository.findByIdForUpdate(resolved.get().getApplicantId()).orElseThrow(InvalidAuthChallengeException::new);
        if(!passwordIdentity.trusted(applicant,identifier)||passwordIdentity.resolve(identifier).filter(a->a.getApplicantId().equals(applicant.getApplicantId())).isEmpty()
                ||!passwordCredentials.existsByApplicantId(applicant.getApplicantId())||isAccountRestricted(applicant))
            return genericDispatchResponse(UUID.randomUUID().toString(),now);
        try {
            passwordAbuse.credentialOperation("RESET_ACCOUNT",applicant.getApplicantId(),null);
            var challenge=issueChallenge(applicant,ApplicantAuthChallenge.Purpose.PASSWORD_RESET,channel,
                email?applicant.getEmail():applicant.getMobileNumber(),now);
            return genericDispatchResponse(challenge.getIssuanceId(),now,challenge.getExpiresAt(),challenge.getResendAvailableAt());
        } catch(OtpRateLimitException | com.zaylope.registration.credentials.PasswordLoginException privateLimit) {
            return genericDispatchResponse(UUID.randomUUID().toString(),now);
        }
    }

    @Transactional(noRollbackFor={InvalidAuthChallengeException.class,OtpAttemptLimitExceededException.class})
    public Applicant verifyPasswordResetOtp(String issuance,String rawIdentifier,String code) {
        String identifier=passwordIdentity.normalize(rawIdentifier);
        if(identifier==null||issuance==null||issuance.length()!=36||code==null||!code.matches("[0-9]{6}"))throw new InvalidAuthChallengeException();
        var channel=identifier.contains("@")?ApplicantVerificationChannel.EMAIL:ApplicantVerificationChannel.MOBILE;
        abuseGuard.check(0,channel,identifier,clientIp(),false);
        long id=challengeRepository.findApplicantIdByIssuanceId(issuance).orElseThrow(InvalidAuthChallengeException::new);
        var applicant=applicantRepository.findByIdForUpdate(id).orElseThrow(InvalidAuthChallengeException::new);
        var challenge=challengeRepository.findByIssuanceIdForUpdate(issuance).orElseThrow(InvalidAuthChallengeException::new);
        if(challenge.getPurpose()!=ApplicantAuthChallenge.Purpose.PASSWORD_RESET||challenge.getChannel()!=channel
            ||!challenge.getApplicant().getApplicantId().equals(id)||!passwordIdentity.trusted(applicant,identifier)
            ||passwordIdentity.resolve(identifier).filter(a->a.getApplicantId().equals(id)).isEmpty()
            ||!passwordCredentials.existsByApplicantId(id)||isAccountRestricted(applicant))throw new InvalidAuthChallengeException();
        String destination=channel==ApplicantVerificationChannel.EMAIL?applicant.getEmail():applicant.getMobileNumber();
        if(!otpHasher.fingerprint("DESTINATION:"+channel+":"+destination).equals(challenge.getDestinationHash()))throw new InvalidAuthChallengeException();
        validateAndConsumeChallenge(challenge,id,channel,destination,code,clock.instant());
        return applicant; // This proof is consumed by the reset writer, never used to create a login session.
    }

	public ApplicantAuthChallengeService(
			ApplicantRepository applicantRepository,
			AffiliateMembershipRepository membershipRepository,
			MembershipActivationPolicy activationPolicy,
			ApplicantAuthChallengeRepository challengeRepository,
			ApplicationEventPublisher eventPublisher,
			VerificationProperties properties,
			MobileOtpDelivery mobileDelivery,
			EmailOtpDelivery emailDelivery,
			ApplicantOtpHasher otpHasher,
			OtpAbuseGuard abuseGuard,
			ApplicantSessionService sessionService,
			Clock clock) {
		this.applicantRepository = applicantRepository;
		this.membershipRepository = membershipRepository;
		this.activationPolicy = activationPolicy;
		this.challengeRepository = challengeRepository;
		this.eventPublisher = eventPublisher;
		this.properties = properties;
		this.mobileDelivery = mobileDelivery;
		this.emailDelivery = emailDelivery;
		this.otpHasher = otpHasher;
		this.abuseGuard = abuseGuard;
		this.sessionService = sessionService;
		this.clock = clock;
		this.passwordIdentity = new com.zaylope.registration.credentials.PasswordLoginIdentity(applicantRepository);
	}

	public record LoginOtpRequestResult(
			boolean accepted,
			String challengeId,
			long resendAfterSeconds,
			long expiresInSeconds,
			Instant serverTime,
			Instant expiresAt,
			Instant resendAvailableAt,
			String message, String outcome) {
        public LoginOtpRequestResult(boolean accepted, String challengeId, long resendAfterSeconds, long expiresInSeconds,
                Instant serverTime, Instant expiresAt, Instant resendAvailableAt, String message) {
            this(accepted, challengeId, resendAfterSeconds, expiresInSeconds, serverTime, expiresAt, resendAvailableAt, message, null);
        }
    }

	public record LoginOtpVerifyResult(
			Applicant applicant,
			ApplicantSessionScope sessionScope,
			String sessionToken,
			boolean draftRecovered) {}

	public record LinkOtpDispatchResult(
			String challengeId,
			ApplicantVerificationChannel channel,
			String maskedDestination,
			long resendAfterSeconds,
			Instant expiresAt,
			Instant resendAvailableAt,
			String deliveryMode) {}

	@Transactional(noRollbackFor = VerificationDeliveryUnavailableException.class)
	public LoginOtpRequestResult requestLoginOtp(String rawIdentifier) {
		return requestContactOtp(rawIdentifier, false);
	}

	@Transactional(noRollbackFor = VerificationDeliveryUnavailableException.class)
	public LoginOtpRequestResult requestRegistrationRecoveryOtp(String rawIdentifier) {
		return requestContactOtp(rawIdentifier, true);
	}

	@Transactional(noRollbackFor = VerificationDeliveryUnavailableException.class)
	public LoginOtpRequestResult requestRegistrationOtp(String rawEmail, String rawMobile) {
		String email = normalizeIdentifier(rawEmail == null ? "" : rawEmail.trim(), true);
		String mobile = IndianMobileNumber.normalize(rawMobile);
		if (!properties.hasOtpHashKey() || !properties.emailEnabled()) throw new VerificationDeliveryUnavailableException();
		abuseGuard.check(0L, ApplicantVerificationChannel.EMAIL, email, clientIp(), true);
		Instant now = clock.instant();
		Optional<Applicant> candidate = applicantRepository.findByActiveEmailKey(email);
		if (candidate.isEmpty()) return genericDispatchResponse(UUID.randomUUID().toString(), now);
		Applicant applicant = applicantRepository.findByIdForUpdate(candidate.get().getApplicantId())
				.orElseThrow(InvalidAuthChallengeException::new);
		if (!email.equals(applicant.getEmail()) || !mobile.equals(applicant.getMobileNumber())
				|| !applicant.isUnverifiedUncommittedDraft() || applicant.isPendingEmailExpiredAt(now)
				|| isAccountRestricted(applicant)) return genericDispatchResponse(UUID.randomUUID().toString(), now);
		try {
			ApplicantAuthChallenge challenge = issueChallenge(applicant, ApplicantAuthChallenge.Purpose.REGISTRATION,
					ApplicantVerificationChannel.EMAIL, email, now);
			return genericDispatchResponse(challenge.getIssuanceId(), now, challenge.getExpiresAt(), challenge.getResendAvailableAt());
		} catch (OtpRateLimitException privateAccountLimit) {
			return genericDispatchResponse(UUID.randomUUID().toString(), now);
		}
	}

	private LoginOtpRequestResult requestContactOtp(String rawIdentifier, boolean recovery) {
		String trimmed = rawIdentifier == null ? "" : rawIdentifier.trim();
		boolean isEmail = trimmed.contains("@");
		String normalizedDestination = normalizeIdentifier(trimmed, isEmail);
		ApplicantVerificationChannel channel = isEmail
				? ApplicantVerificationChannel.EMAIL
				: ApplicantVerificationChannel.MOBILE;

		// A channel-wide outage is independent of account existence: fail uniformly instead of promising a code.
		if (!properties.hasOtpHashKey() || (!properties.emailEnabled() && !properties.mobileEnabled())) {
			throw new VerificationDeliveryUnavailableException();
		}

		// Enforce durable destination & IP send throttling uniformly before account lookup
		abuseGuard.check(0L, channel, abuseDestination(normalizedDestination, isEmail), clientIp(), true);

		Instant now = clock.instant();

        Optional<ResolvedLoginTarget> targetOpt = recovery
                ? resolveRegistrationRecoveryTarget(normalizedDestination, isEmail, now)
                : passwordIdentity.resolve(normalizedDestination)
                        .map(applicant -> new ResolvedLoginTarget(applicant, ApplicantAuthChallenge.Purpose.LOGIN));
        if (targetOpt.isEmpty() || isAccountRestricted(targetOpt.get().applicant())) {
            return genericDispatchResponse(UUID.randomUUID().toString(), now);
        }
        Applicant applicant = applicantRepository.findByIdForUpdate(targetOpt.get().applicant().getApplicantId())
                .orElseThrow(InvalidAuthChallengeException::new);
        if (!matchesContact(applicant, normalizedDestination, isEmail)
                || !recovery && (!passwordIdentity.trusted(applicant, normalizedDestination)
                        || passwordIdentity.resolve(normalizedDestination)
                                .filter(candidate -> candidate.getApplicantId().equals(applicant.getApplicantId())).isEmpty())
                || isAccountRestricted(applicant)) {
            return genericDispatchResponse(UUID.randomUUID().toString(), now);
        }
        String destination = challengeDestination(applicant, normalizedDestination, isEmail);
        if (channel == ApplicantVerificationChannel.EMAIL ? !properties.emailEnabled() : !properties.mobileEnabled()) {
            return genericDispatchResponse(UUID.randomUUID().toString(), now);
        }
        try {
            ApplicantAuthChallenge challenge = issueChallenge(applicant, targetOpt.get().purpose(), channel, destination, now);
            return genericDispatchResponse(challenge.getIssuanceId(), now, challenge.getExpiresAt(), challenge.getResendAvailableAt());
        } catch (OtpRateLimitException privateAccountLimit) {
            return genericDispatchResponse(UUID.randomUUID().toString(), now);
        }
    }

	@Transactional(noRollbackFor = {InvalidAuthChallengeException.class, OtpAttemptLimitExceededException.class})
	public LoginOtpVerifyResult verifyLoginOtp(
			String challengeId,
			String rawIdentifier,
			String code,
			String currentSessionToken) {
		return verifyContactOtp(challengeId, rawIdentifier, code, currentSessionToken, false);
	}

	@Transactional(noRollbackFor = {InvalidAuthChallengeException.class, OtpAttemptLimitExceededException.class})
	public LoginOtpVerifyResult verifyRegistrationRecoveryOtp(String challengeId, String rawIdentifier,
			String code, String currentSessionToken) {
		return verifyContactOtp(challengeId, rawIdentifier, code, currentSessionToken, true);
	}

	@Transactional(noRollbackFor = {InvalidAuthChallengeException.class, OtpAttemptLimitExceededException.class})
	public LoginOtpVerifyResult verifyRegistrationOtp(String challengeId, String rawEmail,
			String code, String currentSessionToken) {
		return verifyContactOtp(challengeId, rawEmail, code, currentSessionToken, false, true);
	}

	private LoginOtpVerifyResult verifyContactOtp(String challengeId, String rawIdentifier, String code,
			String currentSessionToken, boolean recovery) {
		return verifyContactOtp(challengeId, rawIdentifier, code, currentSessionToken, recovery, false);
	}

	private LoginOtpVerifyResult verifyContactOtp(String challengeId, String rawIdentifier, String code,
			String currentSessionToken, boolean recovery, boolean registration) {
		if (challengeId == null || challengeId.isBlank() || code == null || !code.matches("[0-9]{6}")) {
			throw new InvalidAuthChallengeException();
		}
		String trimmed = rawIdentifier == null ? "" : rawIdentifier.trim();
		boolean isEmail = trimmed.contains("@");
		String normalizedDestination;
		try {
			normalizedDestination = normalizeIdentifier(trimmed, isEmail);
		} catch (InvalidMobileNumberException
				| com.zaylope.registration.common.exception.InvalidRegistrationInputException ex) {
			throw new InvalidAuthChallengeException();
		}

		ApplicantVerificationChannel channel = isEmail
				? ApplicantVerificationChannel.EMAIL
				: ApplicantVerificationChannel.MOBILE;
		abuseGuard.check(0L, channel, abuseDestination(normalizedDestination, isEmail), clientIp(), false);
		if ((recovery || registration) && channel != ApplicantVerificationChannel.EMAIL) throw new InvalidAuthChallengeException();

		Long ownerId = challengeRepository.findApplicantIdByIssuanceId(challengeId.trim())
				.orElseThrow(InvalidAuthChallengeException::new);
		// Use applicant -> challenge lock order for issue, resend, contact changes and verification.
		Applicant applicant = applicantRepository.findByIdForUpdate(ownerId)
				.orElseThrow(InvalidAuthChallengeException::new);
		ApplicantAuthChallenge challenge = challengeRepository.findByIssuanceIdForUpdate(challengeId.trim())
				.orElseThrow(InvalidAuthChallengeException::new);
		if (!challenge.getIssuanceId().equals(challengeId.trim())
				|| !challenge.getApplicant().getApplicantId().equals(applicant.getApplicantId())) throw new InvalidAuthChallengeException();

		if (registration ? challenge.getPurpose() != ApplicantAuthChallenge.Purpose.REGISTRATION : recovery
				? challenge.getPurpose() != ApplicantAuthChallenge.Purpose.DRAFT_RECOVERY
						&& challenge.getPurpose() != ApplicantAuthChallenge.Purpose.LEGACY_EMAIL_RECOVERY
						&& challenge.getPurpose() != ApplicantAuthChallenge.Purpose.LOGIN
				: challenge.getPurpose() != ApplicantAuthChallenge.Purpose.LOGIN) {
			throw new InvalidAuthChallengeException();
		}

		if (challenge.getChannel() != channel) {
			throw new InvalidAuthChallengeException();
		}

		if (isAccountRestricted(applicant)) {
			challenge.invalidate(clock.instant());
			challengeRepository.saveAndFlush(challenge);
			throw new InvalidAuthChallengeException();
		}
		if (!matchesContact(applicant, normalizedDestination, isEmail)) {
			throw new InvalidAuthChallengeException();
		}
		if (!recovery && !registration && challenge.getPurpose() == ApplicantAuthChallenge.Purpose.LOGIN
				&& (!passwordIdentity.trusted(applicant, normalizedDestination)
						|| passwordIdentity.resolve(normalizedDestination)
								.filter(candidate -> candidate.getApplicantId().equals(applicant.getApplicantId())).isEmpty())) {
			throw new InvalidAuthChallengeException();
		}

		ApplicantVerificationChannel challengeChannel = challenge.getChannel();
		String boundDestination = challengeDestination(applicant, normalizedDestination, isEmail);
		String expectedDestHash = otpHasher.fingerprint("DESTINATION:" + challengeChannel + ":" + boundDestination);
		if (!expectedDestHash.equals(challenge.getDestinationHash())) {
			throw new InvalidAuthChallengeException();
		}

		Instant now = clock.instant();
		validateAndConsumeChallenge(challenge, applicant.getApplicantId(), challengeChannel, boundDestination, code, now);

		boolean draftRecovered = false;
		ApplicantSessionScope scope;
		if (challenge.getPurpose() == ApplicantAuthChallenge.Purpose.DRAFT_RECOVERY
				|| challenge.getPurpose() == ApplicantAuthChallenge.Purpose.REGISTRATION) {
			if (!applicant.isUnverifiedUncommittedDraft() || applicant.getActiveEmailKey() == null
					|| applicant.isPendingEmailExpiredAt(now)) {
				throw new InvalidAuthChallengeException();
			}
			// Establish verified ownership ONLY for the email proven by OTP; release unverified mobile reservation
			if (registration) applicant.markRegistrationEmailVerified(now);
			else applicant.markEmailVerified(now, Applicant.EMAIL_METHOD_OTP);
			applicantRepository.saveAndFlush(applicant);
			scope = registration ? ApplicantSessionScope.ONBOARDING : ApplicantSessionScope.AUTHENTICATED;
			draftRecovered = true;
		} else {
			if (challenge.getPurpose() == ApplicantAuthChallenge.Purpose.LEGACY_EMAIL_RECOVERY) {
				if (channel != ApplicantVerificationChannel.EMAIL
						|| !Applicant.EMAIL_METHOD_LEGACY_UNKNOWN.equals(applicant.getEmailVerificationMethod())) {
					throw new InvalidAuthChallengeException();
				}
				applicant.markEmailVerified(now, Applicant.EMAIL_METHOD_OTP);
				applicantRepository.saveAndFlush(applicant);
			}
			if (channel == ApplicantVerificationChannel.MOBILE && !applicant.isMobileVerified()) {
				throw new InvalidAuthChallengeException();
			}
			if (channel == ApplicantVerificationChannel.EMAIL && !applicant.isTrustedEmailVerified()) {
				throw new InvalidAuthChallengeException();
			}
			scope = applicant.isContactVerified()
					? ApplicantSessionScope.AUTHENTICATED
					: ApplicantSessionScope.ONBOARDING;
		}

		String rotatedToken = sessionService.rotateSession(applicant, scope, currentSessionToken);
		return new LoginOtpVerifyResult(applicant, scope, rotatedToken, draftRecovered);
	}

	@Transactional(noRollbackFor = VerificationDeliveryUnavailableException.class)
	public LinkOtpDispatchResult sendLinkingOtp(long applicantId) {
		Applicant applicant = applicantRepository.findByIdForUpdate(applicantId)
				.orElseThrow(InvalidAuthChallengeException::new);

		ApplicantVerificationChannel channel;
		String destination;
		if (applicant.isMobileVerified()) {
			if (!properties.mobileEnabled()) {
				throw new VerificationDeliveryUnavailableException();
			}
			channel = ApplicantVerificationChannel.MOBILE;
			destination = applicant.getMobileNumber();
		} else if (applicant.isTrustedEmailVerified()) {
			if (!properties.emailEnabled()) {
				throw new VerificationDeliveryUnavailableException();
			}
			channel = ApplicantVerificationChannel.EMAIL;
			destination = applicant.getEmail();
		} else {
			throw new IllegalStateException("Account has no verified contact available for linking.");
		}

		if (!properties.hasOtpHashKey()) {
			throw new VerificationDeliveryUnavailableException();
		}

		Instant now = clock.instant();
		abuseGuard.check(applicantId, channel, destination, clientIp(), true);
		ApplicantAuthChallenge challenge = issueChallenge(
				applicant,
				ApplicantAuthChallenge.Purpose.LINK_GOOGLE,
				channel,
				destination,
				now);

		String masked = channel == ApplicantVerificationChannel.MOBILE
				? ApplicantContactMasker.maskMobile(destination)
				: ApplicantContactMasker.maskEmail(destination);
		String deliveryMode = (channel == ApplicantVerificationChannel.MOBILE && mobileDelivery.isMock())
				|| (channel == ApplicantVerificationChannel.EMAIL && emailDelivery.isMock())
				? "MOCK" : "PROVIDER";
		return new LinkOtpDispatchResult(
				challenge.getIssuanceId(),
				channel,
				masked,
				properties.resendCooldown().toSeconds(),
				challenge.getExpiresAt(),
				challenge.getResendAvailableAt(),
				deliveryMode);
	}

	@Transactional(noRollbackFor = {InvalidAuthChallengeException.class, OtpAttemptLimitExceededException.class})
	public void verifyLinkingOtp(long applicantId, String code) {
		if (code == null || !code.matches("[0-9]{6}")) {
			throw new InvalidAuthChallengeException();
		}

		Applicant applicant = applicantRepository.findByIdForUpdate(applicantId)
				.orElseThrow(InvalidAuthChallengeException::new);
		ApplicantAuthChallenge challenge = challengeRepository
				.findByApplicantAndPurposeForUpdate(applicantId, ApplicantAuthChallenge.Purpose.LINK_GOOGLE)
				.orElseThrow(InvalidAuthChallengeException::new);

		String destination = challenge.getChannel() == ApplicantVerificationChannel.MOBILE
				? applicant.getMobileNumber()
				: applicant.getEmail();
		if (isAccountRestricted(applicant) || (challenge.getChannel() == ApplicantVerificationChannel.MOBILE
				? !applicant.isMobileVerified() : !applicant.isTrustedEmailVerified())) throw new InvalidAuthChallengeException();

		abuseGuard.check(applicantId, challenge.getChannel(), destination, clientIp(), false);

		String expectedDestHash = otpHasher.fingerprint("DESTINATION:" + challenge.getChannel() + ":" + destination);
		if (!expectedDestHash.equals(challenge.getDestinationHash())) {
			throw new InvalidAuthChallengeException();
		}

		validateAndConsumeChallenge(
				challenge,
				applicantId,
				challenge.getChannel(),
				destination,
				code,
				clock.instant());
	}

	private ApplicantAuthChallenge issueChallenge(
			Applicant applicant,
			ApplicantAuthChallenge.Purpose purpose,
			ApplicantVerificationChannel channel,
			String destination,
			Instant now) {
		long applicantId = applicant.getApplicantId();
		ApplicantAuthChallenge challenge = challengeRepository
				.findByApplicantAndPurposeForUpdate(applicantId, purpose)
				.orElse(null);

		String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(OTP_BOUND));
		String issuanceId = UUID.randomUUID().toString();
		String destHash = otpHasher.fingerprint("DESTINATION:" + channel + ":" + destination);
		String codeHash = hashAuthCode(purpose, issuanceId, applicantId, channel, destination, code);

		if (challenge == null) {
			challenge = new ApplicantAuthChallenge(
					applicant,
					purpose,
					channel,
					destHash,
					codeHash,
					issuanceId,
					now,
					now.plus(properties.otpLifetime()),
					now.plus(properties.resendCooldown()));
		} else {
			challenge.reissue(
					channel,
					destHash,
					codeHash,
					issuanceId,
					now,
					now.plus(properties.otpLifetime()),
					now.plus(properties.resendCooldown()),
					properties.sendWindow(),
					properties.maxSendsPerWindow());
		}

		challengeRepository.saveAndFlush(challenge);
		eventPublisher.publishEvent(new LoginOtpDispatchEvent(issuanceId, channel, destination, code, purpose.name()));
		return challenge;
	}

	private void validateAndConsumeChallenge(
			ApplicantAuthChallenge challenge,
			long applicantId,
			ApplicantVerificationChannel channel,
			String destination,
			String code,
			Instant now) {
		if (challenge.hasExceededAttempts(properties.maxAttempts())) {
			throw new OtpAttemptLimitExceededException();
		}
		if (!"ACTIVE".equals(challenge.getStatus()) || challenge.isConsumed()) {
			throw new InvalidAuthChallengeException();
		}
		if (challenge.isExpiredAt(now)) {
			throw new InvalidAuthChallengeException();
		}
		String expectedHash = hashAuthCode(
				challenge.getPurpose(),
				challenge.getIssuanceId(),
				applicantId,
				channel,
				destination,
				code);
		if (!java.security.MessageDigest.isEqual(
				challenge.getCodeHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
				expectedHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
			challenge.recordFailedAttempt(properties.maxAttempts());
			challengeRepository.saveAndFlush(challenge);
			if (challenge.hasExceededAttempts(properties.maxAttempts())) {
				throw new OtpAttemptLimitExceededException();
			}
			throw new InvalidAuthChallengeException();
		}
		challenge.consume(now);
		challengeRepository.saveAndFlush(challenge);
	}

	private String hashAuthCode(
			ApplicantAuthChallenge.Purpose purpose,
			String issuanceId,
			long applicantId,
			ApplicantVerificationChannel channel,
			String destination,
			String code) {
		return otpHasher.fingerprint("AUTH:" + purpose.name() + "\u0000" + issuanceId + "\u0000"
				+ applicantId + "\u0000" + channel.name() + "\u0000" + destination + "\u0000" + code);
	}

	private Optional<ResolvedLoginTarget> resolveRegistrationRecoveryTarget(String normalized, boolean isEmail, Instant now) {
		if (!isEmail) return Optional.empty();

		Optional<Applicant> verifiedByEmail = applicantRepository.findByEmailAndEmailVerifiedAtIsNotNull(normalized);
		if (verifiedByEmail.isEmpty()) {
			verifiedByEmail = applicantRepository.findLegacyVerifiedByEmailIgnoreCase(normalized);
		}
		verifiedByEmail = verifiedByEmail.filter(a -> a.isEmailVerified()
				&& (a.isTrustedEmailVerified()
						|| Applicant.EMAIL_METHOD_LEGACY_UNKNOWN.equals(a.getEmailVerificationMethod()))
				&& matchesContact(a, normalized, true));
		if (verifiedByEmail.isPresent()) {
			Applicant applicant = verifiedByEmail.get();
			ApplicantAuthChallenge.Purpose purpose = Applicant.EMAIL_METHOD_LEGACY_UNKNOWN.equals(applicant.getEmailVerificationMethod())
							? ApplicantAuthChallenge.Purpose.LEGACY_EMAIL_RECOVERY
							: ApplicantAuthChallenge.Purpose.LOGIN;
			return Optional.of(new ResolvedLoginTarget(applicant, purpose));
		}

		Optional<Applicant> activeDraft = applicantRepository.findByActiveEmailKey(normalized);
		if (activeDraft.isEmpty()) {
			activeDraft = applicantRepository.findLegacyActiveEmailKeyForUpdate(normalized);
		}
		if (activeDraft.isPresent()) {
			Applicant draft = activeDraft.get();
			if (matchesContact(draft, normalized, true)
					&& draft.isUnverifiedUncommittedDraft() && !draft.isPendingEmailExpiredAt(now)) {
				return Optional.of(new ResolvedLoginTarget(draft, ApplicantAuthChallenge.Purpose.DRAFT_RECOVERY));
			}
		}

		return Optional.empty();
	}

	private boolean isAccountRestricted(Applicant applicant) {
		Long applicantId = applicant.getApplicantId();
		if (applicantId == null) {
			return true;
		}
		return activationPolicy.isAccountRestricted(
				applicant,
				membershipRepository.findByApplicantId(applicantId));
	}

	private LoginOtpRequestResult genericDispatchResponse(String challengeId, Instant now) {
		return genericDispatchResponse(
				challengeId,
				now,
				now.plus(properties.otpLifetime()),
				now.plus(properties.resendCooldown()));
	}

	private LoginOtpRequestResult genericDispatchResponse(
			String challengeId,
			Instant now,
			Instant expiresAt,
			Instant resendAvailableAt) {
		return new LoginOtpRequestResult(
				true,
				challengeId,
				Math.max(0, Duration.between(now, resendAvailableAt).toSeconds()),
				Math.max(0, Duration.between(now, expiresAt).toSeconds()),
				now,
				expiresAt,
				resendAvailableAt,
				"If an eligible account matches, check its verified email or mobile for a 6-digit code.");
	}

	private static String normalizeIdentifier(String trimmed, boolean isEmail) {
		if (isEmail) {
			String normalized = com.zaylope.registration.common.validation.ApplicantInputValidator
					.normalizeEmail(trimmed);
			if (normalized == null) {
				throw new com.zaylope.registration.common.exception.InvalidRegistrationInputException(
						"identifier",
						com.zaylope.registration.common.validation.ApplicantInputValidator.LOGIN_IDENTIFIER_MESSAGE);
			}
			return normalized;
		}
		return IndianMobileNumber.normalize(trimmed);
	}

	private static String clientIp() {
		return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs
				? attrs.getRequest().getRemoteAddr()
				: "internal";
	}

	private static String abuseDestination(String normalizedDestination, boolean isEmail) {
		// Domain normalization already happened; preserve distinct case-sensitive local-part identities.
		return normalizedDestination;
	}

	private static String challengeDestination(Applicant applicant, String normalizedDestination, boolean isEmail) {
		return isEmail && !applicant.isEmailCaseSensitive()
				? applicant.getEmail()
				: normalizedDestination;
	}

	private static boolean matchesContact(Applicant applicant, String normalized, boolean isEmail) {
		if (!isEmail) {
			return normalized.equals(applicant.getMobileNumber());
		}
		return applicant.isEmailCaseSensitive()
				? normalized.equals(applicant.getEmail())
				: normalized.equalsIgnoreCase(applicant.getEmail());
	}

	private record ResolvedLoginTarget(Applicant applicant, ApplicantAuthChallenge.Purpose purpose) {}
}
