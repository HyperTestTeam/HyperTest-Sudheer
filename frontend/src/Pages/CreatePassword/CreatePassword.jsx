import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import API from '../../Services/api';
import AuthLayout from '../../Components/Auth/AuthLayout';
import RegistrationStepper from '../Register/components/RegistrationStepper';
import { AuthButton, AuthError, LoadingState, StatusMessage } from '../../Components/Auth/AuthComponents';
import PasswordSuccessDialog from '../../features/auth/PasswordSuccessDialog';
import { passwordFeedback, PASSWORD_MAX_LENGTH, PASSWORD_MIN_LENGTH } from '../../features/auth/passwordCreation';
import { passwordLoginEnabled } from '../../features/auth/passwordLogin';
import PasswordFields from '../../features/auth/PasswordFields';
import { resolvePostAuthRoute } from '../../utils/authRedirect';
import './CreatePassword.css';

export default function CreatePassword() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const [status, setStatus] = useState(null);
  const [statusCheckRequired, setStatusCheckRequired] = useState(false);
  const [loading, setLoading] = useState(true);
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [touched, setTouched] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [success, setSuccess] = useState(false);
  const [now, setNow] = useState(Date.now);
  const lock = useRef(false);
  const alive = useRef(true);
  const navigation = useRef(false);
  const firstInput = useRef(null);
  const feedback = passwordFeedback(password, confirmation);
  const recent = Boolean(status && status.recentAuthentication && now < status.localRecentDeadline);
  const registrationFlow = state?.registrationFlow === true || Boolean(
    status && !['DASHBOARD', 'WELCOME', 'MEMBERSHIP_OVERVIEW'].includes(status.eligibleStep)
  );

  const routeFromCurrentSession = useCallback(async () => {
    try {
      const { data } = await API.get('/auth/session');
      if (data?.authenticated !== true || data?.sessionState !== 'ACTIVE') {
        navigate('/login', { replace: true });
        return true;
      }
      if (data.identityAuthenticated !== true) {
        navigate('/register?step=2', { replace: true });
        return true;
      }
    } catch {
      return false;
    }
    return false;
  }, [navigate]);

  useEffect(() => {
    alive.current = true;
    const clock = setInterval(() => setNow(Date.now()), 1000);
    return () => { alive.current = false; clearInterval(clock); };
  }, []);

  useEffect(() => {
    const abort = new AbortController();
    API.get('/applicants/me/password/status', { signal: abort.signal }).then(({ data }) => {
      if (abort.signal.aborted) return;
      if ((data.configured === true || data.eligibleStep === 'RESTRICTED') && typeof data.eligibleStep === 'string') {
        navigate(resolvePostAuthRoute(data.eligibleStep), { replace: true }); return;
      }
      if (data.configured !== false || typeof data.eligibleStep !== 'string') throw new Error('Unexpected password status.');
      setStatus({ ...data, localRecentDeadline: Date.now() + Math.max(0,
        Date.parse(data.recentAuthenticationExpiresAt) - Date.parse(data.serverTime)) });
      setLoading(false);
    }).catch(failure => {
      if (abort.signal.aborted) return;
      if (failure.response?.data?.code === 'PASSWORD_CREATION_DISABLED') {
        setError('Password setup is not available right now. Please contact support.');
        setLoading(false);
        return;
      }
      if (failure.response?.status === 401
        || ['RESTRICTED_SESSION_SCOPE', 'PASSWORD_SETUP_REQUIRED'].includes(failure.response?.data?.code)) {
        routeFromCurrentSession().then(routed => {
          if (abort.signal.aborted || routed) return;
          setStatusCheckRequired(true);
          setError('Password setup could not be checked. Retry the status check before continuing.');
          setLoading(false);
        });
        return;
      }
      setStatusCheckRequired(true);
      setError('Password setup could not be checked. Retry the status check before continuing.');
      setLoading(false);
    });
    return () => abort.abort();
  }, [navigate, routeFromCurrentSession]);

  const reconcilePasswordStatus = async (showRetryMessage = false) => {
    setLoading(true);
    setStatusCheckRequired(false);
    setError('');
    try {
      const { data } = await API.get('/applicants/me/password/status');
      if (!alive.current) return;
      if ((data.configured === true || data.eligibleStep === 'RESTRICTED') && typeof data.eligibleStep === 'string') {
        setPassword('');
        setConfirmation('');
        navigate(resolvePostAuthRoute(data.eligibleStep), { replace: true });
        return;
      }
      if (data.configured !== false || typeof data.eligibleStep !== 'string') throw new Error('Unexpected password status.');
      setStatus({ ...data, localRecentDeadline: Date.now() + Math.max(0,
        Date.parse(data.recentAuthenticationExpiresAt) - Date.parse(data.serverTime)) });
      if (showRetryMessage) setError('Password setup was not completed. Please try again.');
    } catch (failure) {
      if (!alive.current) return;
      if (failure.response?.data?.code === 'PASSWORD_CREATION_DISABLED') {
        setStatusCheckRequired(false);
        setError('Password setup is not available right now. Please contact support.');
        return;
      }
      if (failure.response?.status === 401
        || ['RESTRICTED_SESSION_SCOPE', 'PASSWORD_SETUP_REQUIRED'].includes(failure.response?.data?.code)) {
        const routed = await routeFromCurrentSession();
        if (routed || !alive.current) return;
      }
      if (failure.response?.status === 401) {
        setPassword('');
        setConfirmation('');
      }
      setStatusCheckRequired(true);
      setError('We could not confirm whether the password was saved. Retry the status check before trying again.');
    } finally {
      if (alive.current) setLoading(false);
    }
  };

  const continueToDestination = async () => {
    if (navigation.current) return;
    navigation.current = true;
    try {
      const { data } = await API.get('/auth/session');
      if (!alive.current) return;
      if (!data.authenticated) navigate('/login', { replace: true });
      else if (data.eligibleStep) navigate(resolvePostAuthRoute(data.eligibleStep), { replace: true });
      else throw new Error('Destination unavailable.');
    } catch {
      if (alive.current) setError('We could not check your next step. Select Continue to retry.');
    } finally { navigation.current = false; }
  };

  const submit = async event => {
    event.preventDefault(); setTouched(true);
    if (lock.current || !recent || !feedback.lengthValid || !feedback.matches) { firstInput.current?.focus(); return; }
    lock.current = true; setBusy(true); setError('');
    try {
      const { data } = await API.post('/applicants/me/password', { password }, { timeout: 15000 });
      if (!alive.current) return;
      if (data.created !== true || data.configured !== true || !data.eligibleStep) throw new Error('Password creation was not confirmed.');
      setPassword(''); setConfirmation(''); setSuccess(true);
    } catch (failure) {
      if (!alive.current) return;
      const code = failure.response?.data?.code;
      if (failure.response?.status === 401
        || ['RESTRICTED_SESSION_SCOPE', 'PASSWORD_SETUP_REQUIRED'].includes(code)) {
        setPassword('');
        setConfirmation('');
        const routed = await routeFromCurrentSession();
        if (routed || !alive.current) return;
      }
      if (code === 'PASSWORD_ALREADY_CONFIGURED') {
        await reconcilePasswordStatus(); return;
      }
      if (code === 'PASSWORD_SCREENING_UNAVAILABLE') {
        setError('Security screening is unavailable. Please try again shortly.');
        return;
      }
      if (code === 'RECENT_AUTHENTICATION_REQUIRED') setStatus(current => current && ({ ...current, recentAuthentication: false }));
      if (!failure.response || failure.response.status >= 500) {
        await reconcilePasswordStatus(true);
        return;
      }
      const safeMessages = {
        PASSWORD_POLICY_FAILED: `Use ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} characters, with no control characters.`,
        PASSWORD_COMPROMISED: 'Choose a less common password. This password is too common or appears in known breaches.',
        PASSWORD_SCREENING_UNAVAILABLE: 'Security screening is unavailable. Please try again shortly.',
        RECENT_AUTHENTICATION_REQUIRED: 'Please sign in again using OTP or Google to create a password.',
        PASSWORD_CREATION_BUSY: 'Password creation is busy. Please retry shortly.',
      };
      setError(safeMessages[code] || 'Password creation could not be confirmed. Please retry.');
    } finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  const reauthenticate = async () => {
    if (lock.current) return;
    lock.current = true; setBusy(true); setError(''); setPassword(''); setConfirmation('');
    try { await API.post('/auth/logout', {}); if (alive.current) navigate('/login', { replace: true }); }
    catch { if (alive.current) setError('Sign out could not be confirmed. Please retry.'); }
    finally { lock.current = false; if (alive.current) setBusy(false); }
  };
  return <AuthLayout title={registrationFlow ? 'Set your password' : 'Create your password'} subtitle="Create a secure password to continue."
    cardSize="credential" cardClassName="zp-create-password"
    cardHeader={registrationFlow ? <RegistrationStepper steps={['Account', 'Verify', 'Password', 'Payment', 'Status']}
      currentStep={3} maxAllowedStep={3} /> : null}>
    {loading ? <LoadingState message="Checking password setup…"/> : <>
      <AuthError error={error}/>
      {statusCheckRequired && <AuthButton variant="secondary" type="button" onClick={reconcilePasswordStatus}>Retry password status</AuthButton>}
      {status && !success && <StatusMessage kind="success">Your contact is verified. Create a password to continue securely.</StatusMessage>}
      {status && !recent && !success && <div className="zp-password-reauth"><p>For your security, sign in again before setting a password.</p><AuthButton type="button" loading={busy} onClick={reauthenticate}>Sign out and authenticate again</AuthButton></div>}
      {status && recent && !success && !statusCheckRequired && <form onSubmit={submit} noValidate className="zp-password-form">
        <PasswordFields password={password} confirmation={confirmation} onPassword={value => { setPassword(value); setError(''); }}
          onConfirmation={setConfirmation} touched={touched} onBlur={() => setTouched(true)} inputRef={firstInput} disabled={busy}
          label="Password" confirmationLabel="Confirm password"/>
        <AuthButton loading={busy} disabled={!feedback.lengthValid || !feedback.matches || !recent}>Create password</AuthButton>
      </form>}
    </>}
    {success && <PasswordSuccessDialog title="Password created successfully!" onContinue={continueToDestination} error={error}
      description={passwordLoginEnabled ? 'You can now sign in using your password, OTP or Google.' : 'Your password is saved. OTP and Google remain available for trusted sign-in.'}/>}
  </AuthLayout>;
}
