import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { ChevronRight, Info, ShieldCheck } from 'lucide-react';
import API from '../../Services/api';
import AuthLayout from '../../Components/Auth/AuthLayout';
import { AuthInput, AuthButton, AuthError, RegistrationStepper } from '../../Components/Auth/AuthComponents';
import OtpInput from '../Register/components/OtpInput';
import { normalizeLoginIdentifier, validateLoginIdentifier } from '../../utils/validation';
import { retryDeadline } from '../../utils/loginCooldown';
import { maskEmail, maskMobile } from '../Register/registrationState';
import VerifiedContactGuidance from '../../Components/Auth/VerifiedContactGuidance';
import './PasswordRecovery.css';

const recoverySteps = ['Request code', 'Verify code', 'New password'];
const formatCountdown = seconds => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;

function RecoveryProgress({ currentStep }) {
  const steps = ['Account', 'Verify', 'Reset'];

  return (
    <nav
      className="zp-recovery-progress"
      aria-label={`Password recovery progress, step ${currentStep} of ${steps.length}`}
    >
      <span className="zp-recovery-progress-count">Step {currentStep} of {steps.length}</span>
      <ol>
        {steps.map((step, index) => (
          <li
            key={step}
            className={index + 1 === currentStep ? 'is-current' : index + 1 < currentStep ? 'is-complete' : ''}
            aria-current={index + 1 === currentStep ? 'step' : undefined}
          >
            <span>{step}</span>
            {index < steps.length - 1 && <ChevronRight size={14} strokeWidth={2} aria-hidden="true" />}
          </li>
        ))}
      </ol>
    </nav>
  );
}

function RecoveryContactPanel({ identifier, disabled, onEdit }) {
  const isEmail = identifier.includes('@');
  const maskedIdentifier = isEmail ? maskEmail(identifier) : maskMobile(identifier);

  return (
    <section className="zp-recovery-contact" aria-label="Recovery contact">
      <div>
        <span className="zp-recovery-contact-label">{isEmail ? 'Email address' : 'Mobile number'}</span>
        <strong>{maskedIdentifier}</strong>
      </div>
      <button
        type="button"
        disabled={disabled}
        onClick={onEdit}
        aria-label={`Edit ${isEmail ? 'email' : 'mobile'} recovery contact`}
      >
        Edit
      </button>
    </section>
  );
}

function RecoveryAlternativePanel({ identifier, disabled, onContinueAlternative }) {
  const isEmail = identifier.includes('@');
  const alternative = isEmail ? 'mobile' : 'email';

  return (
    <aside className="zp-recovery-alternative" aria-label="Alternative recovery option">
      <Info size={18} strokeWidth={2} aria-hidden="true" />
      <div>
        {!isEmail && <h2>Unable to receive OTP?</h2>}
        <p>
          {isEmail
            ? "If your email address isn't verified, recover your account using your verified mobile number."
            : "If your mobile number isn't verified, recover your account using your verified email."}
        </p>
      </div>
      <button
        type="button"
        disabled={disabled}
        onClick={() => onContinueAlternative(alternative)}
      >
        Continue with {alternative}
      </button>
    </aside>
  );
}

export default function ForgotPassword() {
  const location = useLocation(), navigate = useNavigate();
  const verification = location.pathname.endsWith('/verify');
  // History state holds only untrusted public challenge metadata. Neither OTP nor reset authorization is stored here.
  const metadata = verification ? location.state : null;
  const validMetadata = metadata && typeof metadata.challengeId === 'string' && metadata.challengeId.length === 36
    && typeof metadata.identifier === 'string' && Number.isFinite(metadata.expiresAt) && Number.isFinite(metadata.resendAt);
  const [identifier, setIdentifier] = useState(metadata?.identifier || '');
  const [contactTypeHint, setContactTypeHint] = useState(location.state?.contactType || null);
  const [digits, setDigits] = useState(Array(6).fill(''));
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [touched, setTouched] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [locked, setLocked] = useState(false);
  const [retryAt, setRetryAt] = useState(0);
  const [now, setNow] = useState(Date.now);
  const alive = useRef(true), lock = useRef(false);
  const identifierInputRef = useRef(null);
  const identifierType = identifier.trim()
    ? (identifier.trim().includes('@') ? 'email' : 'mobile')
    : contactTypeHint;
  useEffect(() => {
    alive.current = true;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => { alive.current = false; clearInterval(timer); };
  }, []);
  useEffect(() => {
    if (!verification && contactTypeHint) identifierInputRef.current?.focus();
  }, [contactTypeHint, verification]);
  const switchContactType = type => {
    if (busy) return;
    setDigits(Array(6).fill(''));
    setError('');
    setLocked(false);
    setIdentifier('');
    setContactTypeHint(type);
    navigate('/forgot-password', { replace: true, state: { contactType: type, retryAt } });
  };
  const requestCode = async event => {
    event?.preventDefault(); setTouched(true); setSubmitted(true);
    const value = verification ? metadata?.identifier : identifier;
    if (lock.current || retryAt > Date.now() || validateLoginIdentifier(value || '') || (verification && validMetadata && metadata.resendAt > Date.now())) return;
    lock.current = true; setBusy(true); setError('');
    try {
      const { data } = await API.post('/auth/password/reset/request', { identifier: normalizeLoginIdentifier(value) }, { timeout: 15000 });
      if (!alive.current) return;
      const server = Date.parse(data.serverTime), expires = Date.parse(data.expiresAt), resend = Date.parse(data.resendAvailableAt);
      if (data.accepted !== true || typeof data.challengeId !== 'string' || data.challengeId.length !== 36 || ![server, expires, resend].every(Number.isFinite)) throw new Error('Request not confirmed');
      setDigits(Array(6).fill('')); setLocked(false);
      navigate('/forgot-password/verify', { replace: true, state: { identifier: normalizeLoginIdentifier(value), challengeId: data.challengeId,
        expiresAt: Date.now() + expires - server, resendAt: Date.now() + resend - server } });
    } catch (failure) {
      if (!alive.current) return;
      if (failure.response?.status === 429) { setRetryAt(retryDeadline(failure.response.data, failure.response.headers)); setError('Too many recovery requests. Please wait before trying again.'); }
      else setError('Recovery could not be requested. Delivery may be unavailable. Retry later or use OTP or Google login.');
    } finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  const verify = async event => {
    event.preventDefault();
    if (lock.current || !validMetadata || locked || metadata.expiresAt <= Date.now() || retryAt > Date.now() || digits.some(d => !/^\d$/.test(d))) return;
    lock.current = true; setBusy(true); setError('');
    try {
      const { data } = await API.post('/auth/password/reset/verify', { identifier: metadata.identifier, challengeId: metadata.challengeId, code: digits.join('') }, { timeout: 15000 });
      if (!alive.current) return;
      if (data.authorized !== true) throw new Error('Proof not confirmed');
      setDigits(Array(6).fill('')); navigate('/reset-password', { replace: true });
    } catch (failure) {
      if (!alive.current) return;
      const code = failure.response?.data?.code;
      if (code === 'OTP_ATTEMPTS_EXCEEDED') {
        setLocked(true);
        setRetryAt(retryDeadline(failure.response.data, failure.response.headers));
        setError('Too many incorrect codes. Request a new code after the cooldown.');
      }
      else if (failure.response?.status === 429) { setRetryAt(retryDeadline(failure.response.data, failure.response.headers)); setError('Verification is temporarily limited. Please wait and retry.'); }
      else setError('That code is invalid, expired or no longer usable. Check your trusted contact or start recovery again.');
    } finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  const expired = validMetadata && metadata.expiresAt <= now;
  const cooldown = Math.max(0, Math.ceil(((verification && validMetadata ? Math.max(metadata.resendAt, retryAt) : retryAt) - now) / 1000));
  const expiryCountdown = validMetadata ? Math.max(0, Math.ceil((metadata.expiresAt - now) / 1000)) : 0;
  return <AuthLayout title={verification ? 'Verify your identity' : 'Forgot your password?'}
    subtitle={verification ? 'Enter the 6-digit code to continue securely.' : 'Enter your verified mobile number or email address.'}
    cardSize="credential"
    cardClassName={verification ? 'zp-recovery-verify-card' : ''}
    cardHeader={verification
      ? <div className="zp-recovery-card-header">
          <RecoveryProgress currentStep={2}/>
          <span className="zp-recovery-security-icon" aria-hidden="true"><ShieldCheck size={18} strokeWidth={2}/></span>
        </div>
      : <RegistrationStepper steps={recoverySteps} currentStep={1}
          ariaLabel="Password recovery steps" progressLabel="Password recovery progress"/>}>
    <AuthError error={error}/>
    {verification ? validMetadata ? <form className="zp-password-recovery-form zp-recovery-verify-form" onSubmit={verify} noValidate>
      <RecoveryContactPanel
        identifier={metadata.identifier}
        disabled={busy}
        onEdit={() => switchContactType(metadata.identifier.includes('@') ? 'email' : 'mobile')}
      />
      <p className="zp-recovery-delivery-note">If an account matches this contact, use the code issued for it.</p>
      <OtpInput channel="Recovery" value={digits} onChange={value => { setDigits(value); if (error) setError(''); }}
        disabled={busy || locked || expired || retryAt > now} hasError={Boolean(error)}/>
      <p className="zp-recovery-expiry" aria-live="off">Code expires in <strong>{formatCountdown(expiryCountdown)}</strong></p>
      {expired && <p className="zp-password-recovery-expired" role="status">This code has expired. Request a new one.</p>}
      <AuthButton loading={busy} loadingLabel="Verifying..." disabled={locked || expired || retryAt > now || digits.some(d => !/^\d$/.test(d))}>Verify &amp; continue</AuthButton>
      <div className="zp-recovery-resend-row" aria-live="off">
        <span>Didn't receive a code?</span>
        <button type="button" className="zp-password-recovery-resend" disabled={busy || cooldown > 0} onClick={requestCode}>
          {cooldown > 0 ? `Resend code in ${formatCountdown(cooldown)}` : 'Resend code'}
        </button>
      </div>
      <RecoveryAlternativePanel identifier={metadata.identifier} disabled={busy} onContinueAlternative={switchContactType}/>
    </form> : <p className="zp-password-recovery-note">Start recovery to request a new code. Verification cannot continue without a current challenge.</p>
      : <form className="zp-password-recovery-form" onSubmit={requestCode} noValidate>
        <AuthInput id="recovery-identifier" name="identifier" label={identifierType === 'email' ? 'Email address' : identifierType === 'mobile' ? 'Mobile number' : 'Verified mobile number or email address'} type="text" inputMode={identifierType === 'email' ? 'email' : identifierType === 'mobile' ? 'tel' : undefined} autoComplete="username" value={identifier}
          inputRef={identifierInputRef}
          placeholder={identifierType === 'email' ? 'Enter your email address' : identifierType === 'mobile' ? 'Enter your mobile number' : 'Enter mobile number or email'}
          onChange={event => { setIdentifier(event.target.value); setContactTypeHint(null); }} onBlur={() => { if (identifier.length > 0) setTouched(true); }} required disabled={busy}
          error={(submitted || (touched && identifier.length > 0)) ? validateLoginIdentifier(identifier) : ''}/>
        {identifierType
          ? <VerifiedContactGuidance identifier={identifier} disabled={busy} onContinueAlternative={switchContactType}/>
          : <p className="zp-password-recovery-note">Use a verified mobile number or email address.</p>}
        <AuthButton loading={busy} loadingLabel="Sending..." disabled={retryAt > now}>Request recovery code</AuthButton>
      </form>}
    <p className="zp-password-route-links">
      {verification && !validMetadata && <Link to="/forgot-password">Start over</Link>}
      <Link to="/login">{verification ? 'Back to sign in' : 'Back to login'}</Link>
    </p>
  </AuthLayout>;
}
