import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import API from '../../Services/api';
import RegistrationLayout from './components/RegistrationLayout';
import { FormError, LoadingButton, StatusMessage } from './components/FormControls';
import { maskEmail, maskMobile } from './registrationState';
import { resolvePostAuthRoute } from '../../utils/authRedirect';
import './Register.css';

const steps = ['Account', 'Verify', 'Password', 'Payment', 'Status'];

function formatCountdown(totalSeconds) {
  const safeSeconds = Math.max(0, Number(totalSeconds) || 0);
  return `${String(Math.floor(safeSeconds / 60)).padStart(2, '0')}:${String(safeSeconds % 60).padStart(2, '0')}`;
}

export default function RegistrationIdentity() {
  const { state } = useLocation();
  const navigate = useNavigate();
  const email = state?.email;
  const mobileNumber = state?.mobileNumber;
  const [challenge, setChallenge] = useState(state?.challenge || null);
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [retryAt, setRetryAt] = useState(state?.challengeRetryAt || 0);
  const [verifyRetryAt, setVerifyRetryAt] = useState(0);
  const [now, setNow] = useState(Date.now);
  const lock = useRef(false);

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);

  const serverOffset = challenge ? Date.parse(challenge.serverTime) - (challenge.receivedAt || now) : 0;
  const safeOffset = Number.isFinite(serverOffset) ? serverOffset : 0;
  const expiresAt = Date.parse(challenge?.expiresAt);
  const resendAt = Date.parse(challenge?.resendAvailableAt);
  const expiresIn = Number.isFinite(expiresAt) ? Math.max(0, Math.ceil((expiresAt - now - safeOffset) / 1000)) : 0;
  const resendIn = Number.isFinite(resendAt) ? Math.max(0, Math.ceil((resendAt - now - safeOffset) / 1000)) : 0;
  const retryIn = Math.max(0, Math.ceil((retryAt - now) / 1000));
  const verifyRetryIn = Math.max(0, Math.ceil((verifyRetryAt - now) / 1000));

  const requestCode = async () => {
    if (lock.current || !email || !mobileNumber || resendIn > 0 || retryIn > 0) return;
    lock.current = true;
    setBusy(true);
    setError('');
    try {
      const { data } = await API.post('/auth/registration/otp/request', { email, mobileNumber });
      setChallenge({ ...data, receivedAt: Date.now() });
      setRetryAt(0);
      setCode('');
      setNotice('If this is an eligible registration, a six-digit code has been sent to the email address you entered.');
    } catch (failure) {
      if (failure.response?.status === 429) {
        const seconds = Number(failure.response?.data?.retryAfterSeconds)
          || Number(failure.response?.headers?.['retry-after']) || 60;
        setRetryAt(Date.now() + seconds * 1000);
      }
      setError(failure.response?.status === 429
        ? 'Too many code requests. Please wait before requesting another code.'
        : 'Could not request a code. Please try again shortly.');
    } finally {
      lock.current = false;
      setBusy(false);
    }
  };

  const verify = async (event) => {
    event.preventDefault();
    if (lock.current || !challenge?.challengeId || expiresIn === 0 || verifyRetryIn > 0 || !/^[0-9]{6}$/.test(code)) return;
    lock.current = true;
    setBusy(true);
    setError('');
    try {
      const { data } = await API.post('/auth/registration/otp/verify', {
        challengeId: challenge.challengeId, identifier: email, code,
      });
      if (data.authenticated !== true || !data.eligibleStep) throw new Error('Verification was not confirmed.');
      if (data.mobileVerified !== true && data.emailVerified !== true) {
        navigate('/register?step=2', { replace: true });
      } else {
        const { data: password } = await API.get('/applicants/me/password/status');
        if (typeof password?.configured !== 'boolean' || typeof password?.eligibleStep !== 'string') {
          throw new Error('Password setup could not be confirmed.');
        }
        navigate(password.configured ? resolvePostAuthRoute(password.eligibleStep) : '/create-password',
          { replace: true, state: { automaticPasswordSetup: !password.configured, registrationFlow: true } });
      }
    } catch (failure) {
      const codeName = failure.response?.data?.code;
      if (codeName === 'PASSWORD_SETUP_REQUIRED') {
        let password;
        try {
          ({ data: password } = await API.get('/applicants/me/password/status'));
        } catch (statusFailure) {
          setError(statusFailure.response
            ? 'Your verification succeeded, but password setup status could not be confirmed. Refresh to resume securely.'
            : 'Your verification succeeded, but the connection was interrupted while checking password setup. Refresh to resume securely.');
          return;
        }
        if (typeof password?.configured === 'boolean' && typeof password?.eligibleStep === 'string') {
          navigate(password.configured ? resolvePostAuthRoute(password.eligibleStep) : '/create-password',
            { replace: true, state: { automaticPasswordSetup: !password.configured, registrationFlow: true } });
          return;
        }
        setError('Your verification succeeded, but password setup status was incomplete. Refresh to resume securely.');
      } else if (codeName === 'PASSWORD_CREATION_DISABLED') {
        setError('Password setup is required but is not available right now. Please contact support.');
      } else if (failure.response?.status === 429) {
        const seconds = Number(failure.response?.data?.retryAfterSeconds)
          || Number(failure.response?.headers?.['retry-after']) || 60;
        setVerifyRetryAt(Date.now() + seconds * 1000);
        setError('Too many verification attempts. Please wait before trying again.');
      } else if (!failure.response || failure.response.status >= 500) {
        setError('Verification is temporarily unavailable. Your code is preserved; retry shortly.');
      } else {
        setError('That code is invalid or expired. Request a new code if needed.');
      }
    } finally {
      lock.current = false;
      setBusy(false);
    }
  };

  return <RegistrationLayout currentStep={2} maxAllowedStep={2} steps={steps} compactSteps={steps}
    title="Verify your account" subtitle="Choose how you would like to receive your verification code.">
    {!email || !mobileNumber ? <StatusMessage kind="info">
      Your verification request is no longer available. <Link to="/register">Return to registration</Link> to continue.
    </StatusMessage> : <>
      <div role="status" className="zp-draft-summary-card">
        <p>Email: {maskEmail(email)} — available for verification</p>
        <p>Mobile: {maskMobile(mobileNumber)} — available for verification</p>
      </div>
      {notice && <StatusMessage kind="info">{notice}</StatusMessage>}
      {error && <FormError error={error} />}
      <form onSubmit={verify} className="zp-form-column">
        <label htmlFor="registration-email-code">Six-digit email code</label>
        <input id="registration-email-code" type="text" inputMode="numeric" autoComplete="one-time-code"
          pattern="[0-9]{6}" maxLength={6} value={code}
          onChange={event => setCode(event.target.value.replace(/\D/g, '').slice(0, 6))} />
        <p role="status">{expiresIn > 0 ? `Code expires in ${formatCountdown(expiresIn)}` : 'Request a code to continue.'}</p>
        <LoadingButton loading={busy} disabled={busy || expiresIn === 0 || verifyRetryIn > 0 || code.length !== 6}>
          {verifyRetryIn > 0 ? `Try again in ${verifyRetryIn}s` : 'Verify email'}
        </LoadingButton>
      </form>
      <button type="button" onClick={requestCode} disabled={busy || resendIn > 0 || retryIn > 0}>
        {Math.max(resendIn, retryIn) > 0 ? `Request another code in ${formatCountdown(Math.max(resendIn, retryIn))}` : 'Send email code'}
      </button>
      <p><Link to="/register">Change details</Link></p>
    </>}
  </RegistrationLayout>;
}
