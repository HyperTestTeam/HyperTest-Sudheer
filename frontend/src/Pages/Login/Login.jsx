import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import {
  ArrowLeft,
  Eye,
  EyeOff,
  KeyRound,
  LockKeyhole,
  LogIn,
  MessageCircle,
  ShieldCheck,
  Smartphone,
  UserRound,
} from 'lucide-react';
import API from '../../Services/api';
import AuthLayout from '../../Components/Auth/AuthLayout';
import {
  AuthInput,
  AuthButton,
  AuthError,
  LoadingState,
  StatusMessage,
} from '../../Components/Auth/AuthComponents';
import GoogleAuthButton from '../../Components/Auth/GoogleAuthButton';
import GoogleAccountCard from '../../Components/Auth/GoogleAccountCard';
import AccountNotFound from '../../Components/Auth/AccountNotFound';
import AuthDivider from '../../Components/Auth/AuthDivider';
import VerifiedContactGuidance from '../../Components/Auth/VerifiedContactGuidance';
import OtpInput from '../Register/components/OtpInput';
import {
  getEmailDomainSuggestion,
  normalizeLoginIdentifier,
  validateLoginIdentifier,
  validateEmail,
} from '../../utils/validation';
import { hasActiveMembership, resolvePostAuthRoute } from '../../utils/authRedirect';
import { applyLoginCooldown, loginRequestCooldown, retryDeadline } from '../../utils/loginCooldown';
import { passwordLoginEnabled } from '../../features/auth/passwordLogin';
import { passwordRecoveryEnabled } from '../../features/auth/passwordRecovery';
import PasswordSuccessDialog from '../../features/auth/PasswordSuccessDialog';
import '../CreatePassword/CreatePassword.css';
import './Login.css';

function formatCountdown(seconds) {
  const minutes = Math.floor(seconds / 60).toString().padStart(2, '0');
  const remainder = (seconds % 60).toString().padStart(2, '0');
  return `${minutes}:${remainder}`;
}

function restoreLoginChallenge() {
    try {
      const raw = sessionStorage.getItem('zaylopeLoginChallenge');
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed.challengeId === 'string' && typeof parsed.identifier === 'string'
          && normalizeLoginIdentifier(parsed.identifier) && parsed.expiresAt > Date.now() + (parsed.serverOffsetMs || 0)) {
        parsed.maskedDestination = 'Your verified email or mobile';
        return parsed;
      }
      sessionStorage.removeItem('zaylopeLoginChallenge');
    } catch {
      // Ignore storage errors
    }
    return null;
}


export default function Login() {
  const navigate = useNavigate();
  const location = useLocation();
  const [isNarrowViewport, setIsNarrowViewport] = useState(() => window.innerWidth <= 340);
  const registrationRecovery = location.state?.registrationRecovery === true;
  const passwordUpdated = location.state?.passwordUpdated === true;

  // Password and OTP sign-in state
  const [initialChallenge] = useState(restoreLoginChallenge);
  const [loginMethod, setLoginMethod] = useState(passwordLoginEnabled ? 'password' : 'otp');
  const [password, setPassword] = useState('');
  const [passwordShown, setPasswordShown] = useState(false);
  const [passwordRetryAt, setPasswordRetryAt] = useState(0);
  const [passwordSuccess, setPasswordSuccess] = useState(null);
  const passwordNavigationRef = useRef(false);
  const [identifier, setIdentifier] = useState(
    registrationRecovery
      ? location.state?.identifier || ''
      : initialChallenge?.identifier || ''
  );
  const [identifierTypeHint, setIdentifierTypeHint] = useState(null);
  const [identifierTouched, setIdentifierTouched] = useState(false);
  const [submitAttempted, setSubmitAttempted] = useState(false);
  const [otpChallenge, setOtpChallenge] = useState(registrationRecovery ? null : initialChallenge);
  const [otpDigits, setOtpDigits] = useState(Array(6).fill(''));
  const [otpNotice, setOtpNotice] = useState('');
  const navigationTimer = useRef(null);
  const [verificationRetryAt, setVerificationRetryAt] = useState(0);
  const [challengeLocked, setChallengeLocked] = useState(false);
  const [otpVerifiedSuccess, setOtpVerifiedSuccess] = useState(false);
  const [otpPasswordWorkflow, setOtpPasswordWorkflow] = useState('idle');
  const [otpPasswordError, setOtpPasswordError] = useState('');
  const [formError, setFormError] = useState('');
  const [requestFieldError, setRequestFieldError] = useState(false);
  const [loading, setLoading] = useState(false);
  const [recoveryMode, setRecoveryMode] = useState(
    registrationRecovery || Boolean(initialChallenge?.recovery)
  );
  const [requestCooldowns, setRequestCooldowns] = useState({ identifiers: {}, ipDeadline: 0 });
  const identifierInputRef = useRef(null);
  const passwordInputRef = useRef(null);
  const requestSeqRef = useRef(0);
  const submitLockRef = useRef(false);
  const otpPasswordStatusLockRef = useRef(false);

  useEffect(() => {
    const updateViewport = () => setIsNarrowViewport(window.innerWidth <= 340);
    window.addEventListener('resize', updateViewport);
    return () => window.removeEventListener('resize', updateViewport);
  }, []);

  // Google & session state
  const [googleLoading, setGoogleLoading] = useState(false);
  const [checkingSession, setCheckingSession] = useState(true);
  const [activeUser, setActiveUser] = useState(null);
  const [membershipCheckError, setMembershipCheckError] = useState('');
  const [sessionCheckAttempt, setSessionCheckAttempt] = useState(0);
  const [loggingOut, setLoggingOut] = useState(false);
  const [notFoundState, setNotFoundState] = useState(null); // { identifier, identifierType, pictureUrl }

  // Server-backed Google account linking state
  const [linkingState, setLinkingState] = useState(null); // { email, linkingChannel, maskedTarget, pictureUrl }
  const [linkingChallengeSent, setLinkingChallengeSent] = useState(false);
  const [linkingOtpDigits, setLinkingOtpDigits] = useState(Array(6).fill(''));
  const [linkingCooldownAt, setLinkingCooldownAt] = useState(0);
  const [linkingNotice, setLinkingNotice] = useState('');
  const [linkingLoading, setLinkingLoading] = useState(false);

  const [now, setNow] = useState(() => Date.now());
  const cancelPendingLogin = useCallback(() => {
    clearTimeout(navigationTimer.current);
    requestSeqRef.current += 1;
  }, []);

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => { clearInterval(timer); cancelPendingLogin(); };
  }, [cancelPendingLogin]);

  useEffect(() => {
    try {
      if (otpChallenge) sessionStorage.setItem('zaylopeLoginChallenge', JSON.stringify(otpChallenge));
      else sessionStorage.removeItem('zaylopeLoginChallenge');
    } catch { /* Session storage is optional; backend challenge ownership remains authoritative. */ }
  }, [otpChallenge]);


  useEffect(() => {
    let isMounted = true;
    async function checkCurrentSession() {
      try {
        const response = await API.get('/auth/session');
        if (!isMounted) return;
        const sessionData = response?.data;

        if (sessionData?.authenticated && sessionData?.sessionState === 'ACTIVE') {
          const canContinueToDashboard = sessionData.canAccessDashboard ||
            ['DASHBOARD', 'WELCOME', 'MEMBERSHIP_OVERVIEW'].includes(sessionData.eligibleStep);
          if (canContinueToDashboard) {
            try {
              const membershipResponse = await API.get('/applicants/me/membership');
              if (!isMounted) return;
              const membership = membershipResponse?.data;
              if (hasActiveMembership(membership)) {
                navigate('/affiliate', { replace: true });
                return;
              }
              navigate('/register?step=4', { replace: true });
              return;
            } catch (membershipError) {
              if (!isMounted) return;
              if (membershipError.response?.status === 401) {
                setActiveUser(null);
                setFormError('Your session expired. Please sign in again.');
              } else if (membershipError.response?.data?.code === 'PASSWORD_SETUP_REQUIRED'
                  && sessionData.identityAuthenticated === true) {
                try {
                  const { data: passwordStatus } = await API.get('/applicants/me/password/status');
                  if (passwordStatus?.configured === false && passwordStatus.eligibleStep !== 'RESTRICTED') {
                    navigate('/create-password', {
                      replace: true,
                      state: { automaticPasswordSetup: true },
                    });
                    return;
                  }
                  setActiveUser(sessionData);
                  setMembershipCheckError('We could not confirm your membership. Retry the check before continuing.');
                } catch {
                  setActiveUser(sessionData);
                  setMembershipCheckError('Password setup could not be confirmed. Retry the check before continuing.');
                }
              } else {
                setActiveUser(sessionData);
                setMembershipCheckError(
                  'We could not confirm your membership. Retry the check before continuing.'
                );
              }
              return;
            }
          }
          setActiveUser(sessionData);
          return;
        }

        setActiveUser(null);
        if (sessionData?.onboarding?.active) {
          if (sessionData.onboarding.flowType === 'GOOGLE_COMPLETE_PROFILE') {
            navigate('/register', { replace: true });
            return;
          }
          if (sessionData.onboarding.flowType === 'GOOGLE_LINK_ACCOUNT') {
            try {
              const onboardingRes = await API.get('/auth/google/onboarding');
              const data = onboardingRes.data;
              if (isMounted && data?.status === 'LINKING_CONFIRMATION_REQUIRED') {
                setLinkingState({
                  email: data.email,
                  linkingChannel: data.linkingChannel,
                  maskedTarget: data.maskedMobileNumber || data.maskedEmailAddress,
                  pictureUrl: data.pictureUrl || sessionData.onboarding.pictureUrl || null,
                });
              }
            } catch {
              // Falls back cleanly to login
            }
          }
        }
      } catch {
        if (isMounted) {
          setActiveUser(null);
        }
      } finally {
        if (isMounted) {
          setCheckingSession(false);
        }
      }
    }

    checkCurrentSession();
    return () => {
      isMounted = false;
    };
  }, [navigate, sessionCheckAttempt]);

  const trimmedIdentifier = identifier.trim();
  const identifierType = trimmedIdentifier
    ? (trimmedIdentifier.includes('@') ? 'email' : 'mobile')
    : identifierTypeHint;
  const liveIdentifierError = recoveryMode ? validateEmail(identifier) : validateLoginIdentifier(identifier);
  const shouldShowIdentifierError = (identifierTouched && identifier.length > 0) || submitAttempted;
  const identifierValidationMessage = recoveryMode
    ? liveIdentifierError
    : trimmedIdentifier
      ? 'Enter a valid mobile number or email.'
      : 'Enter your mobile number or email.';
  const identifierFieldError = (requestFieldError ? formError : '')
    || (shouldShowIdentifierError && liveIdentifierError ? identifierValidationMessage : '');
  const identifierSuggestion =
    (identifierTouched || submitAttempted) && trimmedIdentifier.includes('@')
      ? getEmailDomainSuggestion(identifier)
      : null;


  const routeAfterAuth = async (options = {}) => {
    let sessionData;
    try {
      const { data } = await API.get('/auth/session');
      if (data?.authenticated !== true || data?.sessionState !== 'ACTIVE') {
        setFormError('Your sign-in session expired. Please sign in again.');
        return false;
      }
      sessionData = data;
    } catch (failure) {
      setFormError(failure.response
        ? 'We could not confirm your account status. Please retry.'
        : 'Unable to connect. Please try again.');
      return false;
    }

    let authoritativeStep = sessionData.eligibleStep;
    if (sessionData.identityAuthenticated === true) {
      try {
        const passwordStatus = options.passwordStatus
          || (await API.get('/applicants/me/password/status')).data;
        if (typeof passwordStatus?.configured !== 'boolean'
            || typeof passwordStatus?.eligibleStep !== 'string') {
          throw new Error('Password status was incomplete.');
        }
        if (passwordStatus.configured === false && passwordStatus.eligibleStep !== 'RESTRICTED') {
          navigate('/create-password', {
            replace: true,
            state: { automaticPasswordSetup: true },
          });
          return true;
        }
        authoritativeStep = passwordStatus.eligibleStep;
      } catch (failure) {
        if (failure.response?.data?.code === 'PASSWORD_CREATION_DISABLED') {
          authoritativeStep = sessionData.eligibleStep;
        } else if (failure.response?.data?.code === 'PASSWORD_SETUP_REQUIRED') {
          navigate('/create-password', {
            replace: true,
            state: { automaticPasswordSetup: true },
          });
          return true;
        } else {
          setFormError(failure.response?.status === 401
            ? 'Your sign-in session expired. Please sign in again.'
            : 'Password setup could not be confirmed. Please retry.');
          return false;
        }
      }
    }

    if (!authoritativeStep) {
      setFormError('Your next account step could not be confirmed. Please retry.');
      return false;
    }

    let targetRoute = resolvePostAuthRoute(authoritativeStep);
    if (targetRoute === '/affiliate') {
      if (sessionData.canAccessDashboard !== true) {
        targetRoute = '/register?step=4';
      } else {
        try {
          const { data: membership } = await API.get('/applicants/me/membership');
          if (!hasActiveMembership(membership)) targetRoute = '/register?step=4';
        } catch (failure) {
          setFormError(failure.response?.status === 401
            ? 'Your sign-in session expired. Please sign in again.'
            : 'We could not confirm your membership. Please retry.');
          return false;
        }
      }
    }

    navigate(targetRoute, {
      replace: true,
      state: options.justAuthenticated ? { justAuthenticated: true } : undefined,
    });
    return true;
  };

  const checkOtpPasswordSetup = async (fallbackEligibleStep) => {
    if (otpPasswordStatusLockRef.current) return;
    otpPasswordStatusLockRef.current = true;
    setOtpPasswordWorkflow('checking');
    setOtpPasswordError('');
    const requestSeq = requestSeqRef.current;
    try {
      const statusResult = await API.get('/applicants/me/password/status');
      if (requestSeq !== requestSeqRef.current) return;

      const statusData = statusResult?.data;
      if (typeof statusData?.configured !== 'boolean' || typeof statusData?.eligibleStep !== 'string') {
        setOtpPasswordWorkflow('unavailable');
        setOtpPasswordError('Your sign-in is verified, but required password setup could not be confirmed. Retry the check to continue.');
        return;
      }
      const continued = await routeAfterAuth({
        justAuthenticated: true,
        passwordStatus: statusData,
      });
      if (!continued) {
        setOtpPasswordWorkflow('unavailable');
        setOtpPasswordError('Your account or membership status could not be confirmed. Retry to continue.');
      }
    } catch (failure) {
      if (requestSeq === requestSeqRef.current) {
        if (failure.response?.data?.code === 'PASSWORD_CREATION_DISABLED') {
          navigate(resolvePostAuthRoute(fallbackEligibleStep), { replace: true });
        } else if (failure.response?.status === 401) {
          navigate('/login', { replace: true });
        } else {
          setOtpPasswordWorkflow('unavailable');
          setOtpPasswordError('Your sign-in is verified, but required password setup could not be confirmed. Retry the check to continue.');
        }
      }
    } finally {
      otpPasswordStatusLockRef.current = false;
    }
  };

  const continuePasswordLogin = () => {
    if (!passwordSuccess || passwordNavigationRef.current) return;
    passwordNavigationRef.current = true;
    clearTimeout(navigationTimer.current);
    routeAfterAuth({ justAuthenticated: true });
  };

  const switchLoginMethod = (method) => {
    if (loading || googleLoading || Boolean(passwordSuccess)) return;
    setLoginMethod(method);
    setRecoveryMode(false);
    setPassword('');
    setPasswordShown(false);
    setFormError('');
    setRequestFieldError(false);
    setSubmitAttempted(false);
    setIdentifierTouched(false);
    setTimeout(() => {
      if (method === 'password' && normalizeLoginIdentifier(identifier)) {
        passwordInputRef.current?.focus();
      } else {
        identifierInputRef.current?.focus();
      }
    }, 0);
  };

  const handlePasswordLogin = async (event) => {
    event.preventDefault();
    setSubmitAttempted(true);
    if (submitLockRef.current || loading || googleLoading || passwordRetryAt > Date.now() || passwordSuccess) return;
    if (validateLoginIdentifier(identifier) || !password) {
      if (validateLoginIdentifier(identifier)) {
        identifierInputRef.current?.focus();
      } else {
        passwordInputRef.current?.focus();
      }
      setFormError('');
      return;
    }
    submitLockRef.current = true;
    setLoading(true);
    setFormError('');
    const seq = ++requestSeqRef.current;
    try {
      const { data } = await API.post('/auth/password/login', { identifier: normalizeLoginIdentifier(identifier), password }, { timeout: 15000 });
      if (seq !== requestSeqRef.current) return;
      if (data.authenticated !== true || data.sessionScope !== 'AUTHENTICATED' || !data.eligibleStep) throw new Error('Authentication not confirmed.');
      setPassword('');
      setSubmitAttempted(false);
      setOtpChallenge(null);
      setPasswordSuccess(data.eligibleStep);
    } catch (failure) {
      if (seq !== requestSeqRef.current) return;
      if (failure.response?.status === 429) {
        const data = failure.response.data;
        const deadline = retryDeadline(data, failure.response.headers, Date.now());
        setPasswordRetryAt(deadline);
        setFormError('Too many sign-in attempts. Try again later or use a verification code.');
      } else if (failure.response?.status === 403 && failure.response?.data?.code === 'ACCOUNT_RESTRICTED') {
        setFormError('This account is restricted. Contact support for help.');
      } else if (failure.response?.status === 401) {
        setFormError('Invalid login credentials.');
      } else {
        setFormError(failure.response
          ? 'Sign-in service is temporarily unavailable. Please try again.'
          : 'Unable to connect. Please try again.');
      }
    } finally {
      if (seq === requestSeqRef.current) {
        submitLockRef.current = false;
        setLoading(false);
      }
    }
  };

  const resetToFreshLogin = (clearIdentifier = false) => {
    // Retire this client's abandoned challenge. Backend expiry/cooldown remain authoritative;
    // a later issuance replaces the old issuance ID and hash rather than reusing its code.
    clearTimeout(navigationTimer.current);
    setVerificationRetryAt(0);
    setChallengeLocked(false);
    setRequestFieldError(false);
    requestSeqRef.current += 1;
    submitLockRef.current = false;
    setNotFoundState(null);
    setOtpChallenge(null);
    setOtpDigits(Array(6).fill(''));
    setOtpNotice('');
    setOtpVerifiedSuccess(false);
    setOtpPasswordWorkflow('idle');
    setOtpPasswordError('');
    otpPasswordStatusLockRef.current = false;
    setLinkingState(null);
    setLinkingChallengeSent(false);
    setLinkingOtpDigits(Array(6).fill(''));
    setLinkingNotice('');
    setFormError('');
    setSubmitAttempted(false);
    setIdentifierTouched(false);
    if (clearIdentifier) {
      setIdentifier('');
      setIdentifierTypeHint(null);
      setTimeout(() => identifierInputRef.current?.focus(), 0);
    }
  };

  const switchContactType = (type) => {
    if (loading || googleLoading) return;
    resetToFreshLogin(true);
    setPassword('');
    setPasswordShown(false);
    setIdentifierTypeHint(type);
  };

  const handleRequestOtp = async (e) => {
    e?.preventDefault();
    if (loading || googleLoading || submitLockRef.current
      || loginRequestCooldown(requestCooldowns, identifier) > 0) return;

    setSubmitAttempted(true);
    const validationError = recoveryMode ? validateEmail(identifier) : validateLoginIdentifier(identifier);
    if (validationError) {
      identifierInputRef.current?.focus();
      return;
    }

    const requestSeq = ++requestSeqRef.current;
    submitLockRef.current = true;
    setLoading(true);
    setFormError('');
    setOtpNotice('');
    setOtpVerifiedSuccess(false);
    setOtpPasswordWorkflow('idle');
    setOtpPasswordError('');

    try {
      const cleanIdentifier = normalizeLoginIdentifier(identifier) || identifier.trim();
      const response = await API.post(recoveryMode ? '/auth/recovery/otp/request' : '/auth/login/otp/request', {
        identifier: cleanIdentifier,
      });
      if (requestSeq !== requestSeqRef.current) return;

      const data = response.data;
      if (!recoveryMode && data.outcome && data.outcome !== 'CHALLENGE_INITIATED') {
        setOtpChallenge(null);
        setFormError('We could not start verification. Please retry or use a trusted sign-in method.');
        return;
      }
      if (data.accepted !== true || typeof data.challengeId !== 'string' || !data.challengeId.trim()) {
        setFormError("We couldn't complete your request. Please try again shortly.");
        return;
      }
      const nowMs = Date.now();
      setNow(nowMs);
      setRequestCooldowns(current => applyLoginCooldown(current, cleanIdentifier, data, {}, nowMs));
      const serverTimeMs = Date.parse(data.serverTime);
      const serverOffsetMs = Number.isFinite(serverTimeMs) ? serverTimeMs - nowMs : 0;
      const expiresAt = Date.parse(data.expiresAt);
      const resendAt = Date.parse(data.resendAvailableAt);
      setOtpChallenge({
        challengeId: data.challengeId,
        recovery: recoveryMode,
        identifier: cleanIdentifier,
        maskedDestination: 'Your verified email or mobile',
        serverOffsetMs,
        resendAt: Number.isFinite(resendAt)
          ? resendAt
          : nowMs + serverOffsetMs + Number(data.resendAfterSeconds || 60) * 1000,
        expiresAt: Number.isFinite(expiresAt)
          ? expiresAt
          : nowMs + serverOffsetMs + Number(data.expiresInSeconds || 300) * 1000,
      });
      setOtpDigits(Array(6).fill(''));
      setChallengeLocked(false);
      setVerificationRetryAt(0);
      setOtpNotice(
        data.message ||
        'If an eligible account matches, a 6-digit verification code has been sent.'
      );
    } catch (err) {
      if (requestSeq !== requestSeqRef.current) return;
      const status = err.response?.status;
      const code = err.response?.data?.code;
      if (status === 429) {
        const responseNow = Date.now();
        setNow(responseNow);
        setRequestCooldowns(current => applyLoginCooldown(current, identifier, err.response?.data || {}, err.response?.headers || {}, responseNow));
        if (otpChallenge) {
          setOtpChallenge((current) =>
            current
              ? {
                ...current,
                resendAt: retryDeadline(err.response?.data, err.response?.headers) + current.serverOffsetMs,
              }
              : current
          );
        }
        setFormError('');
      } else if (status === 400) {
        setRequestFieldError(true);
        const backendError = err.response?.data?.errors?.[0]?.message;
        setFormError(
          backendError ||
          err.response?.data?.detail ||
          'Enter a valid 10-digit mobile number or email address.'
        );
      } else if (
        status === 503 ||
        code === 'DATABASE_UNAVAILABLE' ||
        code === 'VERIFICATION_DELIVERY_UNAVAILABLE'
      ) {
        setFormError(
          err.response?.data?.detail ||
          'Verification service is temporarily unavailable. Your input is preserved — please retry shortly.'
        );
      } else if (!err.response) {
        setFormError(
          'Unable to reach ZayloPe servers. Check your internet connection and try again.'
        );
      } else {
        setFormError(
          err.response?.data?.detail ||
          'Unable to send verification code right now. Please try again.'
        );
      }
    } finally {
      submitLockRef.current = false;
      if (requestSeq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    if (loading || submitLockRef.current || !otpChallenge || otpVerifiedSuccess || challengeLocked || verificationRetryAt > Date.now()) return;

    const code = otpDigits.join('');
    if (code.length !== 6 || otpDigits.some((d) => !/^\d$/.test(d))) {
      setFormError('Enter the 6-digit verification code.');
      return;
    }

    const requestSeq = ++requestSeqRef.current;
    submitLockRef.current = true;
    setLoading(true);
    setFormError('');

    try {
      const response = await API.post(otpChallenge.recovery ? '/auth/recovery/otp/verify' : '/auth/login/otp/verify', {
        challengeId: otpChallenge.challengeId,
        identifier: otpChallenge.identifier,
        code,
      });
      if (requestSeq !== requestSeqRef.current) return;

      if (response.data?.authenticated !== true || response.data?.sessionScope !== 'AUTHENTICATED' || !response.data?.eligibleStep) {
        setFormError('Authentication could not be confirmed. Please retry.');
        return;
      }

      setOtpVerifiedSuccess(true);
      setOtpDigits(Array(6).fill(''));
      try { sessionStorage.removeItem('zaylopeLoginChallenge'); } catch { /* Optional storage. */ }
      if (!otpChallenge.recovery) {
        await checkOtpPasswordSetup(response.data.eligibleStep);
      } else {
        await routeAfterAuth({
          justAuthenticated: true,
        });
      }
    } catch (err) {
      if (requestSeq !== requestSeqRef.current) return;
      const status = err.response?.status;
      const codeName = err.response?.data?.code;
      if (codeName === 'OTP_ATTEMPTS_EXCEEDED') {
        setChallengeLocked(true);
        setFormError('Too many incorrect attempts. Request a new code after the timer ends.');
      } else if (status === 429) {
        setVerificationRetryAt(retryDeadline(err.response?.data, err.response?.headers));
        setFormError('Too many verification attempts. Wait for the retry timer.');
      } else if (status === 410 || codeName === 'OTP_EXPIRED') {
        setFormError('This verification code has expired. Request a new code below.');
      } else if (status === 503 || codeName === 'DATABASE_UNAVAILABLE') {
        setFormError('Authentication service is temporarily unavailable. Please retry.');
      } else if (status === 401) {
        setOtpChallenge(null);
        setOtpDigits(Array(6).fill(''));
        setFormError('Your verification request expired. Request a new code to continue.');
      } else if (!err.response) {
        setFormError('Network error while verifying your code. Please retry.');
      } else {
        setFormError(
          'That code is incorrect or expired. Check it and try again, or request a new code.'
        );
      }
    } finally {
      submitLockRef.current = false;
      if (requestSeq === requestSeqRef.current) {
        setLoading(false);
      }
    }
  };

  const handleGoogleSuccess = async (credential) => {
    if (googleLoading || loading) return;
    const requestSeq = ++requestSeqRef.current;
    setGoogleLoading(true);
    setFormError('');
    setNotFoundState(null);

    try {
      const response = await API.post('/auth/google', { credential, intent: 'LOGIN' });
      if (requestSeq !== requestSeqRef.current) return;
      const data = response.data;

      if (data.status === 'AUTHENTICATED') {
        routeAfterAuth({ justAuthenticated: true });
      } else if (data.status === 'ACCOUNT_NOT_FOUND') {
        setNotFoundState({
          identifier: data.email || '',
          identifierType: 'email',
          pictureUrl: data.pictureUrl || null,
        });
      } else if (data.status === 'NEEDS_PROFILE_COMPLETION') {
        navigate('/register', { replace: true });
      } else if (data.status === 'LINKING_CONFIRMATION_REQUIRED') {
        setLinkingState({
          email: data.email,
          linkingChannel: data.linkingChannel,
          maskedTarget: data.maskedMobileNumber || data.maskedEmailAddress,
          pictureUrl: data.pictureUrl || null,
        });
        setLinkingChallengeSent(false);
        setLinkingOtpDigits(Array(6).fill(''));
        setLinkingNotice('');
      }
    } catch (err) {
      if (requestSeq !== requestSeqRef.current) return;
      const status = err.response?.status;
      const code = err.response?.data?.code;
      if (status === 503 || code === 'GOOGLE_AUTH_UNAVAILABLE') {
        setFormError(
          'Google sign-in is temporarily unavailable. You can still log in with your mobile or email code below.'
        );
      } else if (status === 401 || code === 'INVALID_GOOGLE_TOKEN' || code === 'GOOGLE_EMAIL_UNVERIFIED') {
        setFormError(
          err.response?.data?.detail ||
          'We could not verify your Google account. Please sign in with Google again or use mobile/email OTP.'
        );
      } else if (code === 'GOOGLE_IDENTITY_CONFLICT') {
        setFormError(
          err.response?.data?.detail ||
          'This account is already linked to another Google profile.'
        );
      } else if (!err.response) {
        setFormError('Unable to reach ZayloPe servers. Please check your internet connection.');
      } else {
        setFormError(
          err.response?.data?.detail ||
          'Google sign-in could not be completed. Please try again or use your mobile or email.'
        );
      }
    } finally {
      if (requestSeq === requestSeqRef.current) {
        setGoogleLoading(false);
      }
    }
  };

  const handleSendLinkingOtp = async () => {
    if (linkingLoading) return;
    setLinkingLoading(true);
    setFormError('');
    setLinkingNotice('');

    try {
      const res = await API.post('/auth/google/link/send-otp', {});
      const data = res.data;
      setLinkingChallengeSent(true);
      setLinkingOtpDigits(Array(6).fill(''));
      setLinkingCooldownAt(Date.now() + Number(data.resendAfterSeconds || 60) * 1000);
      setLinkingNotice(
        data.deliveryMode === 'MOCK'
          ? `Test verification code generated for ${data.maskedDestination}. Check backend terminal logs.`
          : `A 6-digit verification code was sent to ${data.maskedDestination}.`
      );
    } catch (err) {
      const retry = Number(err.response?.data?.retryAfterSeconds || 0);
      if (retry > 0) {
        setLinkingCooldownAt(Date.now() + retry * 1000);
      }
      if (err.response?.status === 401) {
        setLinkingState(null);
        setFormError('Your Google sign-in timed out. Please continue with Google again.');
      } else {
        setFormError(
          err.response?.data?.detail || 'Could not send verification code. Please try again.'
        );
      }
    } finally {
      setLinkingLoading(false);
    }
  };

  const handleConfirmLinking = async (e) => {
    e.preventDefault();
    const code = linkingOtpDigits.join('');
    if (linkingLoading || code.length !== 6) return;

    setLinkingLoading(true);
    setFormError('');

    try {
      await API.post('/auth/google/link/verify', { otpCode: code });
      routeAfterAuth({ justAuthenticated: true });
    } catch (err) {
      if (err.response?.status === 401) {
        setLinkingState(null);
        setFormError('Your Google sign-in timed out. Please continue with Google again.');
      } else {
        setFormError(
          err.response?.data?.detail ||
          'Invalid or expired verification code. Please check and try again.'
        );
      }
    } finally {
      setLinkingLoading(false);
    }
  };

  const handleCancelLinking = async () => {
    setLinkingLoading(true);
    try {
      await API.post('/auth/google/cancel', {});
    } catch {
      // Best-effort clear
    } finally {
      setLinkingState(null);
      setLinkingChallengeSent(false);
      setLinkingOtpDigits(Array(6).fill(''));
      setLinkingNotice('');
      setFormError('');
      setLinkingLoading(false);
    }
  };

  const handleLogout = async () => {
    setLoggingOut(true);
    try {
      await API.post('/auth/logout');
      sessionStorage.removeItem('zaylopeToken');
      sessionStorage.removeItem('zaylopeUserName');
      sessionStorage.removeItem('zaylopeEmail');
      setActiveUser(null);
      resetToFreshLogin(true);
    } catch {
      setFormError('Unable to sign out. Please check your connection and try again.');
    } finally {
      setLoggingOut(false);
    }
  };

  const otpResendCooldown = otpChallenge
    ? Math.max(loginRequestCooldown(requestCooldowns, otpChallenge.identifier, now),
      Math.max(0, Math.ceil((otpChallenge.resendAt - (now + otpChallenge.serverOffsetMs)) / 1000)))
    : 0;
  const requestCooldown = loginRequestCooldown(requestCooldowns, identifier, now);
  const otpExpiresIn = otpChallenge
    ? Math.max(0, Math.ceil((otpChallenge.expiresAt - (now + otpChallenge.serverOffsetMs)) / 1000))
    : 0;
  const isOtpExpired = Boolean(otpChallenge && otpExpiresIn === 0);
  const linkingCooldown = Math.max(0, Math.ceil((linkingCooldownAt - now) / 1000));
  const activeIdentityAuthenticated = Boolean(activeUser && (activeUser.identityAuthenticated
    ?? (activeUser.sessionScope === 'AUTHENTICATED')));

  let cardTitle = recoveryMode ? 'Sign in or recover your application' : 'Welcome back!';
  let cardSubtitle = recoveryMode
    ? 'We’ll send a code if this email matches an account or unfinished application.'
    : 'Sign in to your ZayloPe account.';

  if (notFoundState) {
    cardTitle = null;
    cardSubtitle = null;
  } else if (linkingState) {
    cardTitle = 'Confirm your existing account';
    cardSubtitle = 'Verify ownership before connecting Google to your account.';
  } else if (activeUser) {
    cardTitle = activeIdentityAuthenticated ? 'Welcome back!' : 'Saved registration';
    cardSubtitle = activeIdentityAuthenticated ? 'You are signed in and ready to continue.' : 'Verify a contact to continue your registration.';
  } else if (otpChallenge) {
    cardTitle = otpVerifiedSuccess ? 'Identity verified' : 'Enter verification code';
    cardSubtitle = null;
  }

  const isPasswordView = Boolean(passwordLoginEnabled && loginMethod === 'password' && !recoveryMode);
  const otpHeader = otpChallenge ? (
    <span className="zp-login-otp-heading-icon" aria-hidden="true">
      <ShieldCheck size={20} strokeWidth={2} />
    </span>
  ) : null;

  return (
    <AuthLayout
      cardSize="credential"
      layoutVariant="login"
      title={cardTitle}
      subtitle={cardSubtitle}
      cardHeader={otpHeader}
    >
      {passwordUpdated && <StatusMessage kind="success">Password updated successfully. Please sign in again.</StatusMessage>}
      {checkingSession ? (
        <LoadingState message="Checking account status…" />
      ) : activeUser ? (
        <div className="zp-active-session-card">
          {formError && <AuthError error={formError} onDismiss={() => setFormError('')} />}
          {membershipCheckError && (
            <>
              <AuthError error={membershipCheckError} />
              <AuthButton
                type="button"
                variant="secondary"
                onClick={() => {
                  setMembershipCheckError('');
                  setCheckingSession(true);
                  setSessionCheckAttempt((attempt) => attempt + 1);
                }}
              >
                Retry membership check
              </AuthButton>
            </>
          )}
          <div className="zp-session-user-avatar" aria-hidden="true">
            {(activeUser.fullName || 'Z').charAt(0).toUpperCase()}
          </div>
          <p className="zp-session-welcome-msg">
            {activeIdentityAuthenticated ? 'Signed in as ' : 'Saved registration for '}
            <strong className="zp-session-user-name">
              {activeUser.fullName || 'Applicant'}
            </strong>
          </p>
          <StatusMessage kind={activeUser.eligibleStep === 'RESTRICTED' ? 'error' : activeIdentityAuthenticated ? 'success' : 'info'}>
            {activeUser.eligibleStep === 'RESTRICTED'
              ? 'This account currently has a restriction notice.'
              : !activeIdentityAuthenticated
                ? 'Your draft is saved. Contact ownership has not been verified.'
                : activeUser.canAccessDashboard && !membershipCheckError
                  ? 'Your ZayloPe lifetime membership is active.'
                  : 'Your ZayloPe account session is active.'}
          </StatusMessage>
          <div className="zp-session-actions">
            <AuthButton
              variant="primary"
              disabled={Boolean(membershipCheckError)}
              onClick={() => routeAfterAuth()}
            >
              {activeUser.eligibleStep === 'RESTRICTED'
                ? 'View Account Status'
                : activeUser.canAccessDashboard
                  ? 'Open Membership Card'
                  : 'Continue Application'}
            </AuthButton>
            <AuthButton
              variant="secondary"
              loading={loggingOut}
              disabled={loggingOut}
              onClick={handleLogout}
            >
              Sign out / Use another account
            </AuthButton>
          </div>
        </div>
      ) : notFoundState ? (
        <AccountNotFound
          identifier={notFoundState.identifier}
          identifierType={notFoundState.identifierType}
          pictureUrl={notFoundState.pictureUrl}
          onCreateAccount={() => navigate('/register')}
          onTryAnother={() => resetToFreshLogin(true)}
          onBackToLogin={() => resetToFreshLogin(false)}
        />
      ) : linkingState ? (
        <form onSubmit={handleConfirmLinking} className="zp-linking-confirm-box zp-form-column-wide" noValidate>
          <GoogleAccountCard
            email={linkingState.email}
            pictureUrl={linkingState.pictureUrl}
            badgeMode="linking"
            onUseDifferentAccount={handleCancelLinking}
            disabled={linkingLoading}
          />

          <div className="zp-linking-info">
            <p className="zp-linking-desc">
              An existing ZayloPe account matches this email. Confirm ownership with a 6-digit
              verification code sent to{' '}
              <strong>{linkingState.maskedTarget || 'your verified contact'}</strong>.
            </p>
          </div>

          {linkingNotice && <StatusMessage kind="success">{linkingNotice}</StatusMessage>}
          {formError && <AuthError error={formError} onDismiss={() => setFormError('')} />}

          {!linkingChallengeSent ? (
            <div className="zp-linking-actions">
              <AuthButton
                type="button"
                variant="primary"
                loading={linkingLoading}
                onClick={handleSendLinkingOtp}
              >
                Send verification code
              </AuthButton>
            </div>
          ) : (
            <>
              <div className="zp-login-otp-wrap">
                <OtpInput
                  channel={linkingState.linkingChannel === 'EMAIL' ? 'Email' : 'Mobile'}
                  value={linkingOtpDigits}
                  onChange={setLinkingOtpDigits}
                  disabled={linkingLoading}
                  hasError={Boolean(formError)}
                />
              </div>

              <div className="zp-linking-actions">
                <AuthButton
                  type="submit"
                  variant="primary"
                  loading={linkingLoading}
                  disabled={linkingLoading || linkingOtpDigits.some((d) => !/^\d$/.test(d))}
                >
                  Confirm &amp; Continue
                </AuthButton>
                <AuthButton
                  type="button"
                  variant="secondary"
                  disabled={linkingLoading || linkingCooldown > 0}
                  onClick={handleSendLinkingOtp}
                >
                  {linkingCooldown > 0 ? `Resend in ${linkingCooldown}s` : 'Resend code'}
                </AuthButton>
              </div>
            </>
          )}
        </form>
      ) : otpChallenge ? (
        <form onSubmit={handleVerifyOtp} className="zp-linking-confirm-box zp-otp-verify-form zp-form-column" noValidate>
          {otpVerifiedSuccess ? (
            <div className="zp-otp-verified-actions" aria-live="polite">
              <StatusMessage kind="success">Your identity is verified.</StatusMessage>
              {otpPasswordWorkflow === 'checking' && <LoadingState message="Checking password setup…"/>}
              {otpPasswordWorkflow === 'unavailable' && (
                <>
                  <AuthError error={otpPasswordError}/>
                  <AuthButton type="button"
                    disabled={otpPasswordWorkflow === 'checking'}
                    onClick={checkOtpPasswordSetup}>
                    Retry password status
                  </AuthButton>
                </>
              )}
            </div>
          ) : (
            <>
          <VerifiedContactGuidance
            identifier={otpChallenge.identifier}
            disabled={loading}
            showMaskedIdentifier
            showAlternative={!otpChallenge.recovery}
            onChangeIdentifier={() => switchContactType(otpChallenge.identifier.includes('@') ? 'email' : 'mobile')}
            onContinueAlternative={switchContactType}
          />
          <p className="zp-otp-help-row" role="status">{otpNotice || 'If your details match an eligible account, a verification code will arrive shortly.'}</p>

          {formError && <AuthError error={formError} onDismiss={() => setFormError('')} />}

          <div className="zp-login-otp-wrap">
            <OtpInput
              channel={otpChallenge.identifier.includes('@') ? 'Email' : 'Mobile'}
              value={otpDigits}
              onChange={(digits) => {
                setOtpDigits(digits);
                if (formError) setFormError('');
              }}
              disabled={loading || otpVerifiedSuccess || isOtpExpired || challengeLocked || verificationRetryAt > now}
              hasError={Boolean(formError)}
              isSuccess={otpVerifiedSuccess}
            />
            {isOtpExpired ? (
              <p className="zp-otp-expired-note" role="status">
                Code expired. Request a new code below.
              </p>
            ) : (
              <p className="zp-otp-timer-note" aria-live="off">
                Code expires in {formatCountdown(otpExpiresIn)}
              </p>
            )}
          </div>

          <div className="zp-linking-actions">
            <AuthButton
              type="submit"
              variant="primary"
              loading={loading}
              loadingLabel="Verifying…"
              disabled={
                loading ||
                otpVerifiedSuccess ||
                isOtpExpired ||
                challengeLocked || verificationRetryAt > now ||
                otpDigits.some((d) => !/^\d$/.test(d))
              }
            >
              {otpChallenge.recovery ? 'Verify & Continue' : 'Verify & Sign In'}
            </AuthButton>
            {verificationRetryAt > now && <p role="status">Retry verification in {formatCountdown(Math.ceil((verificationRetryAt - now) / 1000))}</p>}
            <p className="zp-otp-resend-row">
              Didn&apos;t receive the code?{' '}
              {otpResendCooldown > 0 ? (
                <span className="zp-otp-resend-wait">Resend in {formatCountdown(otpResendCooldown)}</span>
              ) : (
                <button
                  type="button"
                  className="zp-otp-resend-link"
                  disabled={loading}
                  onClick={handleRequestOtp}
                >
                  Resend code
                </button>
              )}
            </p>
            {passwordLoginEnabled && !otpChallenge.recovery && <button type="button" className="zp-login-text-btn" disabled={loading || otpVerifiedSuccess}
              onClick={() => { resetToFreshLogin(false); switchLoginMethod('password'); }}>
              Use password instead
            </button>}
          </div>
            </>
          )}
        </form>
      ) : (
        <div className="zp-form-column">
          {recoveryMode && (
            <button
              type="button"
              className="zp-login-back-btn"
              disabled={loading || googleLoading}
              onClick={() => {
                if (recoveryMode) {
                  resetToFreshLogin(false);
                  setRecoveryMode(false);
                  setLoginMethod('otp');
                }
              }}
            >
              <ArrowLeft size={16} aria-hidden="true" />
              <span>Back to login</span>
            </button>
          )}

          {passwordLoginEnabled && !recoveryMode && (
            <div className="zp-login-method-switcher" role="group" aria-label="Login method">
              <button
                type="button"
                className={`zp-login-method-tab${isPasswordView ? ' is-active' : ''}`}
                aria-pressed={isPasswordView}
                disabled={loading || googleLoading || Boolean(passwordSuccess)}
                onClick={() => switchLoginMethod('password')}
              >
                <LockKeyhole size={16} aria-hidden="true" />
                Password
              </button>
              <button
                type="button"
                className={`zp-login-method-tab${!isPasswordView ? ' is-active' : ''}`}
                aria-pressed={!isPasswordView}
                disabled={loading || googleLoading || Boolean(passwordSuccess)}
                onClick={() => switchLoginMethod('otp')}
              >
                <Smartphone size={16} aria-hidden="true" />
                OTP
              </button>
            </div>
          )}
          <form className="zp-login-form" onSubmit={isPasswordView ? handlePasswordLogin : handleRequestOtp} noValidate>
            <AuthInput
              id="login-identifier"
              name="identifier"
              maxLength={254}
              label={recoveryMode ? 'Saved email address' : identifierType === 'email' ? 'Email address' : identifierType === 'mobile' ? 'Mobile number' : 'Mobile number or email'}
              type="text"
              inputMode={recoveryMode || identifierType === 'email' ? 'email' : identifierType === 'mobile' ? 'tel' : undefined}
              inputRef={identifierInputRef}
              leadingIcon={<UserRound size={18} aria-hidden="true" />}
              value={identifier}
              onChange={(e) => {
                requestSeqRef.current += 1;
                setIdentifier(e.target.value);
                setIdentifierTypeHint(null);
                setRequestFieldError(false);
                if (formError) setFormError('');
                if (submitAttempted) setSubmitAttempted(false);
              }}
              onBlur={() => { if (identifier.length > 0) setIdentifierTouched(true); }}
              placeholder={recoveryMode
                ? (isNarrowViewport ? 'Email address' : 'Enter your email address')
                : identifierType === 'email'
                  ? 'Enter your email address'
                  : identifierType === 'mobile'
                    ? (isNarrowViewport ? 'Mobile number' : 'Enter your mobile number')
                    : (isNarrowViewport ? 'Mobile or email' : 'Enter mobile number or email')}
              helperText={recoveryMode
                ? 'Use the email address linked to your application.'
                : identifierType ? undefined : 'Use a verified mobile number or email.'}
              autoComplete="username"
              disabled={loading || googleLoading}
              error={identifierFieldError}
              suggestion={identifierSuggestion}
              onApplySuggestion={(suggestion) => {
                if (loading || googleLoading) return;
                setIdentifier(suggestion);
                setIdentifierTypeHint(null);
                setRequestFieldError(false);
                setIdentifierTouched(true);
                setFormError('');
              }}
            />
            {!recoveryMode && identifierType && (
              <VerifiedContactGuidance
                identifier={identifier}
                disabled={loading || googleLoading}
                onContinueAlternative={switchContactType}
              />
            )}

            {isPasswordView && (
              <AuthInput
                id="login-password"
                name="password"
                label="Password"
                labelAction={passwordRecoveryEnabled ? (
                  <Link to="/forgot-password" className="zp-login-forgot-link">
                    Forgot password?
                  </Link>
                ) : null}
                type={passwordShown ? 'text' : 'password'}
                leadingIcon={<KeyRound size={18} aria-hidden="true" />}
                autoComplete="current-password"
                placeholder={isNarrowViewport ? 'Your password' : 'Enter your password'}
                autoCapitalize="none"
                spellCheck={false}
                inputRef={passwordInputRef}
                value={password}
                onChange={(event) => {
                  setPassword(event.target.value);
                  if (formError) setFormError('');
                }}
                disabled={loading || googleLoading || Boolean(passwordSuccess)}
                error={submitAttempted && !password ? 'Enter your password.' : ''}
                suffix={
                  <button
                    type="button"
                    className="zp-login-password-toggle"
                    aria-label={passwordShown ? 'Hide password' : 'Show password'}
                    aria-pressed={passwordShown}
                    disabled={loading || googleLoading}
                    onClick={() => setPasswordShown((current) => !current)}
                  >
                    {passwordShown
                      ? <EyeOff size={19} aria-hidden="true" />
                      : <Eye size={19} aria-hidden="true" />}
                  </button>
                }
              />
            )}

            {formError && !requestFieldError && (
              <div className="zp-login-failure-box">
                <AuthError error={formError} onDismiss={() => setFormError('')} />
              </div>
            )}

            <div className="zp-login-actions">
              <AuthButton
                type="submit"
                variant="primary"
                loading={loading}
                disabled={
                  loading ||
                  googleLoading ||
                  Boolean(passwordSuccess) ||
                  (isPasswordView ? passwordRetryAt > now : requestCooldown > 0)
                }
                icon={isPasswordView ? <LogIn size={17} /> : <MessageCircle size={17} />}
                loadingLabel={isPasswordView ? 'Logging in…' : 'Sending code…'}
              >
                {isPasswordView
                  ? 'Log in'
                  : recoveryMode
                    ? 'Get recovery code'
                    : requestCooldown > 0
                      ? `Try again in ${formatCountdown(requestCooldown)}`
                      : 'Send OTP'}
              </AuthButton>
              {isPasswordView && passwordRetryAt > now && (
                <p className="zp-login-request-note" role="status" aria-live="off">
                  Try again in {formatCountdown(Math.ceil((passwordRetryAt - now) / 1000))}.
                </p>
              )}
              {!isPasswordView && requestCooldown > 0 && (
                <p className="zp-login-request-note" role="status">
                  You can request another code when the timer ends.
                </p>
              )}
            </div>
          </form>

          {registrationRecovery && location.state?.registrationDetails && (
            <p className="zp-login-switch-prompt">
              Need to change your details?{' '}
              <Link
                to="/register"
                state={{ registrationDetails: location.state.registrationDetails }}
                className="zp-login-switch-link"
              >
                Return to registration
              </Link>
            </p>
          )}

          {!recoveryMode && (
            <>
              <AuthDivider text="or" />
              <GoogleAuthButton
                onSuccess={handleGoogleSuccess}
                onError={(msg) =>
                  setFormError(msg || 'Google sign-in could not be completed. Please try again.')
                }
                loading={googleLoading}
                text="Continue with Google"
                disabled={loading}
              />

              <div className="zp-login-footer-links">
                <p className="zp-login-switch-prompt">
                  New?{' '}
                  <Link
                    to="/register"
                    state={location.state?.registrationDetails
                      ? { registrationDetails: location.state.registrationDetails }
                      : undefined}
                    className="zp-login-switch-link"
                  >
                    Create an account
                  </Link>
                </p>
                <p className="zp-login-switch-prompt zp-login-resume-prompt">
                  Already started registration?{' '}
                  <button
                    type="button"
                    className="zp-login-subtle-link"
                    disabled={loading || googleLoading}
                    onClick={() => {
                      resetToFreshLogin(false);
                      setPassword('');
                      setLoginMethod('otp');
                      setRecoveryMode(true);
                    }}
                  >
                    Resume
                  </button>
                </p>
              </div>
            </>
          )}
        </div>
      )}
      {passwordSuccess && <PasswordSuccessDialog title="Login successful!" description="Welcome back to ZayloPe." onContinue={continuePasswordLogin}/>}
    </AuthLayout>
  );
}

