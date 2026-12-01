import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff } from 'lucide-react';
import API from '../../Services/api';
import AuthLayout from '../../Components/Auth/AuthLayout';
import { AuthInput, AuthButton, AuthError, LoadingState, RegistrationStepper } from '../../Components/Auth/AuthComponents';
import PasswordFields from '../../features/auth/PasswordFields';
import PasswordSuccessDialog from '../../features/auth/PasswordSuccessDialog';
import { passwordFeedback } from '../../features/auth/passwordCreation';
import './PasswordRecovery.css';

export default function PasswordUpdatePage({ mode = 'reset' }) {
  const change = mode === 'change';
  const navigate = useNavigate();
  const [loading, setLoading] = useState(true);
  const [ready, setReady] = useState(false);
  const [needsAuth, setNeedsAuth] = useState(false);
  const [deadline, setDeadline] = useState(0);
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [currentPassword, setCurrentPassword] = useState('');
  const [currentShown, setCurrentShown] = useState(false);
  const [touched, setTouched] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [success, setSuccess] = useState(null);
  const alive = useRef(true), lock = useRef(false), redirected = useRef(false);
  const feedback = passwordFeedback(password, confirmation);
  useEffect(() => {
    alive.current = true;
    const abort = new AbortController();
    API.get(change ? '/applicants/me/password/status' : '/auth/password/reset/status', { signal: abort.signal }).then(({ data }) => {
      if (abort.signal.aborted) return;
      if (change && data.configured === false) { navigate('/create-password', { replace: true }); return; }
      if (change && !data.recentAuthentication) { setNeedsAuth(true); setLoading(false); return; }
      if ((change && data.configured !== true) || (!change && data.authorized !== true)) throw new Error('Authorization unavailable');
      const expiry = Date.parse(change ? data.recentAuthenticationExpiresAt : data.expiresAt) - Date.parse(data.serverTime);
      if (!Number.isFinite(expiry) || expiry <= 0) throw new Error('Authorization expired');
      setDeadline(Date.now() + expiry); setReady(true); setLoading(false);
    }).catch(failure => {
      if (abort.signal.aborted) return;
      if (change && failure.response?.status === 401) { navigate('/login', { replace: true }); return; }
      setError('Authorization is unavailable or expired. Start again before updating your password.'); setLoading(false);
    });
    return () => { alive.current = false; abort.abort(); };
  }, [change, navigate]);
  useEffect(() => {
    if (!deadline || success) return;
    const timer = setTimeout(() => { setReady(false); setPassword(''); setConfirmation(''); setCurrentPassword(''); setNeedsAuth(change); setError('Authorization expired. Please start again.'); }, Math.max(0, deadline - Date.now()));
    return () => clearTimeout(timer);
  }, [deadline, success, change]);
  const continueAfterSuccess = () => {
    if (redirected.current || !success) return;
    redirected.current = true;
    if (change) {
      ['zaylopeToken', 'zaylopeUserName', 'zaylopeEmail'].forEach(key => sessionStorage.removeItem(key));
    }
    navigate('/login', { replace: true });
  };
  const submit = async event => {
    event.preventDefault(); setTouched(true);
    if (lock.current || !ready || Date.now() >= deadline || !feedback.lengthValid || !feedback.matches || (change && !currentPassword)) return;
    lock.current = true; setBusy(true); setError('');
    try {
      const { data } = await API.post(change ? '/applicants/me/password/change' : '/auth/password/reset/confirm',
        change ? { currentPassword, password, confirmPassword: confirmation } : { password }, { timeout: 15000 });
      if (!alive.current) return;
      if (data.updated !== true || (change && !data.eligibleStep)) throw new Error('Update not confirmed');
      setPassword(''); setConfirmation(''); setCurrentPassword(''); setTouched(false);
      if (change) {
        ['zaylopeToken', 'zaylopeUserName', 'zaylopeEmail'].forEach(key => sessionStorage.removeItem(key));
        navigate('/login', { replace: true, state: { passwordUpdated: true } });
        return;
      }
      setSuccess(data);
    } catch (failure) {
      if (!alive.current) return;
      const code = failure.response?.data?.code;
      if (code === 'PASSWORD_NOT_CONFIGURED') { navigate('/create-password', { replace: true }); return; }
      if (failure.response?.status === 401 || code === 'RECENT_AUTHENTICATION_REQUIRED') {
        setReady(false); setNeedsAuth(change); setPassword(''); setConfirmation(''); setCurrentPassword('');
      }
      const messages = {
        CURRENT_PASSWORD_INVALID: 'The current password could not be verified.', PASSWORD_REUSE: 'Choose a different password from your current password.',
        PASSWORD_CONFIRMATION_MISMATCH: 'Enter the same new password in both fields.',
        PASSWORD_COMPROMISED: 'Choose a less common password. This password is too common or appears in known breaches.',
        PASSWORD_SCREENING_UNAVAILABLE: 'Security screening is unavailable. Please retry; your password has not been confirmed as updated.',
        RECENT_AUTHENTICATION_REQUIRED: 'Sign in again using OTP or Google before changing your password.',
        RESET_AUTHORIZATION_INVALID: 'Recovery authorization expired or was used. Start recovery again.',
        PASSWORD_POLICY_FAILED: 'Use 8–128 characters, with no control characters.',
      };
      setError(messages[code] || 'Password update could not be confirmed. Please retry safely.');
    } finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  const authenticateAgain = async () => {
    if (lock.current) return; lock.current = true; setBusy(true);
    try { await API.post('/auth/logout', {}); navigate('/login', { replace: true }); }
    catch { setError('Sign out could not be confirmed. Please retry.'); }
    finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  return <AuthLayout title={change ? 'Change your password' : 'Reset your password'} subtitle={change ? 'Keep your ZayloPe account secure.' : 'Choose a new password for your account.'}
    cardSize="credential" cardClassName="zp-create-password zp-password-update"
    cardHeader={!change && <RegistrationStepper steps={['Request code', 'Verify code', 'New password']} currentStep={3}
      ariaLabel="Password recovery steps" progressLabel="Password recovery progress"/>}>
    {loading ? <LoadingState message="Checking secure authorization…"/> : <>
      <AuthError error={error}/>
      {needsAuth && !success && <AuthButton type="button" loading={busy} onClick={authenticateAgain}>Sign out and authenticate again</AuthButton>}
      {ready && !success && <form className="zp-password-form" onSubmit={submit} noValidate>
        {change && <AuthInput id="current-password" name="currentPassword" label="Current password" type={currentShown ? 'text' : 'password'} autoComplete="current-password"
          value={currentPassword} placeholder="Enter current password" autoCapitalize="none" spellCheck={false} onChange={e => setCurrentPassword(e.target.value)} required disabled={busy}
          suffix={<button type="button" className="zp-password-toggle" aria-label={currentShown ? 'Hide current password' : 'Show current password'} aria-pressed={currentShown} onClick={() => setCurrentShown(v => !v)} disabled={busy}>{currentShown ? <EyeOff size={19}/> : <Eye size={19}/>}</button>}/>}
        <PasswordFields password={password} confirmation={confirmation} onPassword={setPassword} onConfirmation={setConfirmation} touched={touched} onBlur={() => setTouched(true)} disabled={busy}/>
        <AuthButton loading={busy} disabled={!feedback.lengthValid || !feedback.matches || (change && !currentPassword)}>{change ? 'Update password' : 'Reset password'}</AuthButton>
      </form>}
      {!success && <p className="zp-password-route-links">{!change && <Link to="/forgot-password">Start recovery again</Link>}<Link to="/login">Back to login</Link></p>}
    </>}
    {success && <PasswordSuccessDialog title={change ? 'Password updated successfully!' : 'Password reset successfully!'}
      description={change ? 'Your account password has been securely updated. Sign in again with your new password.' : 'You can now sign in with your new password.'} onContinue={continueAfterSuccess}/>}
  </AuthLayout>;
}
