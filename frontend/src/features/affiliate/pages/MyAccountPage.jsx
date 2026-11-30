import { useEffect, useRef, useState } from 'react';
import { Download, Eye, EyeOff, LockKeyhole, Save } from 'lucide-react';
import { Link, useNavigate, useOutletContext, useSearchParams } from 'react-router-dom';
import API from '../../../Services/api';
import { AuthButton, AuthError, AuthInput, StatusMessage } from '../../../Components/Auth/AuthComponents';
import PasswordFields from '../../auth/PasswordFields';
import { passwordCreationEnabled, passwordFeedback } from '../../auth/passwordCreation';
import { passwordRecoveryEnabled } from '../../auth/passwordRecovery';
import { downloadReceiptPdf } from '../../../utils/receiptPdf';
import AccountSecurityPanel from '../components/account/AccountSecurityPanel';
import AccountAvatar from '../components/account/AccountAvatar';
import '../styles/myAccount.css';

const sections = [
  ['profile', 'Profile'],
  ['security', 'Account Security'],
  ['password', 'Manage Password'],
  ['membership', 'Membership'],
];

function isProfile(value) {
  return value && typeof value.fullName === 'string'
    && typeof value.mobileNumber === 'string'
    && typeof value.emailAddress === 'string'
    && typeof value.mobileVerified === 'boolean'
    && typeof value.emailVerified === 'boolean';
}

function dateLabel(value) {
  const date = value ? new Date(value) : null;
  return date && Number.isFinite(date.getTime())
    ? date.toLocaleDateString('en-IN', { year: 'numeric', month: 'short', day: 'numeric' })
    : 'Not available';
}

function formatAmount(amountPaise, currency) {
  if (!Number.isSafeInteger(amountPaise) || amountPaise < 0 || !currency) return null;
  try {
    return new Intl.NumberFormat('en-IN', { style: 'currency', currency }).format(amountPaise / 100);
  } catch {
    return null;
  }
}

function ProfileSection({ onNameUpdated }) {
  const [profile, setProfile] = useState(null);
  const [fullName, setFullName] = useState('');
  const [loadAttempt, setLoadAttempt] = useState(0);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const requestLock = useRef(false);

  useEffect(() => {
    let active = true;
    API.get('/applicants/me/profile')
      .then(({ data }) => {
        if (!isProfile(data)) throw new Error('Profile response was incomplete.');
        if (active) {
          setProfile(data);
          setFullName(data.fullName);
          setError('');
        }
      })
      .catch(() => {
        if (active) setError('Your profile could not be loaded. Retry to check your account details.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [loadAttempt]);

  const saveProfile = async event => {
    event.preventDefault();
    const requestedName = fullName.trim();
    if (requestLock.current || busy || !profile || !requestedName || requestedName.length > 150) return;
    requestLock.current = true;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const { data } = await API.put('/applicants/me/profile', { fullName: requestedName });
      if (!isProfile(data)) throw new Error('Profile update response was incomplete.');
      setProfile(data);
      setFullName(data.fullName);
      onNameUpdated?.(data.fullName);
      setNotice('Your profile was updated.');
    } catch (failure) {
      const validationFailed = failure.response?.status === 400;
      setError(validationFailed
        ? 'Enter a valid full name and try again.'
        : 'Your profile could not be saved. Check your connection and retry.');
    } finally {
      requestLock.current = false;
      setBusy(false);
    }
  };

  return (
    <section className="af-panel af-account-panel" aria-labelledby="af-profile-title">
      <h2 id="af-profile-title">Profile</h2>
      <p>Review your account details. Contact details can be verified from Account Security.</p>
      {loading && <p role="status">Loading your profile…</p>}
      {!loading && error && !profile && (
        <div className="af-account-feedback">
          <p role="alert">{error}</p>
          <button
            type="button"
            onClick={() => {
              setLoading(true);
              setError('');
              setLoadAttempt(value => value + 1);
            }}
          >
            Retry
          </button>
        </div>
      )}
      {!loading && profile && (
        <>
          <div className="af-account-profile-summary">
            <AccountAvatar name={profile.fullName} />
            <div>
              <strong>{profile.fullName}</strong>
              <span>Applicant profile</span>
            </div>
          </div>
          <form className="af-account-profile-form" onSubmit={saveProfile} noValidate>
            <label htmlFor="af-account-full-name">Full name</label>
            <input
              id="af-account-full-name"
              name="fullName"
              autoComplete="name"
              maxLength={150}
              required
              value={fullName}
              onChange={event => {
                setFullName(event.target.value);
                setError('');
                setNotice('');
              }}
              aria-describedby={error ? 'af-account-profile-error' : undefined}
              disabled={busy}
            />
            {error && <p id="af-account-profile-error" className="af-account-error" role="alert">{error}</p>}
            {notice && <p className="af-account-success" role="status">{notice}</p>}
            <button
              type="submit"
              className="af-primary"
              disabled={busy || !fullName.trim() || fullName.trim() === profile.fullName}
            >
              <Save size={16} aria-hidden="true" />
              {busy ? 'Saving…' : 'Save changes'}
            </button>
          </form>
          <dl className="af-account-details">
            <div>
              <dt>Email address</dt>
              <dd>
                <span>{profile.emailAddress}</span>
                <small className={profile.emailVerified ? 'is-verified' : 'is-unverified'}>
                  {profile.emailVerified ? 'Verified' : 'Not verified'}
                </small>
              </dd>
            </div>
            <div>
              <dt>Mobile number</dt>
              <dd>
                <span>{profile.mobileNumber}</span>
                <small className={profile.mobileVerified ? 'is-verified' : 'is-unverified'}>
                  {profile.mobileVerified ? 'Verified' : 'Not verified'}
                </small>
              </dd>
            </div>
          </dl>
        </>
      )}
    </section>
  );
}

function PasswordSection() {
  const navigate = useNavigate();
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(passwordCreationEnabled);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);
  const [recentDeadline, setRecentDeadline] = useState(0);
  const [needsAuth, setNeedsAuth] = useState(false);
  const [editing, setEditing] = useState(true);
  const [currentPassword, setCurrentPassword] = useState('');
  const [currentShown, setCurrentShown] = useState(false);
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [passwordTouched, setPasswordTouched] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({ current: '', password: '', confirmation: '' });
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState('');
  const requestLock = useRef(false);
  const feedback = passwordFeedback(password, confirmation);

  useEffect(() => {
    let active = true;
    if (!passwordCreationEnabled) return undefined;
    const abort = new AbortController();
    API.get('/applicants/me/password/status', { signal: abort.signal })
      .then(({ data }) => {
        if (typeof data?.configured !== 'boolean') throw new Error('Password status response was incomplete.');
        const remaining = Date.parse(data.recentAuthenticationExpiresAt) - Date.parse(data.serverTime);
        const recentlyAuthenticated = data.recentAuthentication === true && Number.isFinite(remaining) && remaining > 0;
        if (active) {
          setStatus(data);
          setRecentDeadline(recentlyAuthenticated ? Date.now() + remaining : 0);
          setNeedsAuth(data.configured && !recentlyAuthenticated);
          setError('');
          setFormError('');
        }
      })
      .catch(() => {
        if (active) setError('Password status could not be confirmed. Retry before changing account credentials.');
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
      abort.abort();
    };
  }, [retry]);

  useEffect(() => {
    if (!recentDeadline) return undefined;
    const timer = window.setTimeout(() => {
      setNeedsAuth(true);
      setCurrentPassword('');
      setPassword('');
      setConfirmation('');
      setFieldErrors({ current: '', password: '', confirmation: '' });
      setFormError('Recent authentication expired. Sign in again before changing your password.');
    }, Math.max(0, recentDeadline - Date.now()));
    return () => window.clearTimeout(timer);
  }, [recentDeadline]);

  const clearForm = () => {
    setCurrentPassword('');
    setCurrentShown(false);
    setPassword('');
    setConfirmation('');
    setPasswordTouched(false);
    setFieldErrors({ current: '', password: '', confirmation: '' });
  };

  const authenticateAgain = async () => {
    if (requestLock.current || busy) return;
    requestLock.current = true;
    setBusy(true);
    setFormError('');
    try {
      await API.post('/auth/logout', {});
      navigate('/login', { replace: true });
    } catch {
      setFormError('Sign out could not be confirmed. Please retry.');
    } finally {
      requestLock.current = false;
      setBusy(false);
    }
  };

  const submitPasswordChange = async event => {
    event.preventDefault();
    setPasswordTouched(true);
    if (requestLock.current || busy || !recentDeadline || Date.now() >= recentDeadline
      || !currentPassword || !feedback.lengthValid || !feedback.matches) return;
    requestLock.current = true;
    setBusy(true);
    setFormError('');
    setFieldErrors({ current: '', password: '', confirmation: '' });
    try {
      const { data } = await API.post('/applicants/me/password/change',
        { currentPassword, password, confirmPassword: confirmation }, { timeout: 15000 });
      if (data.updated !== true || typeof data.eligibleStep !== 'string' || !data.eligibleStep) {
        throw new Error('Password change response was incomplete.');
      }
      clearForm();
      ['zaylopeToken', 'zaylopeUserName', 'zaylopeEmail'].forEach(key => sessionStorage.removeItem(key));
      navigate('/login', { replace: true, state: { passwordUpdated: true } });
    } catch (failure) {
      const code = failure.response?.data?.code;
      if (code === 'PASSWORD_NOT_CONFIGURED') {
        navigate('/create-password', { replace: true });
        return;
      }
      if (failure.response?.status === 401) {
        clearForm();
        navigate('/login', { replace: true });
        return;
      }
      if (code === 'RECENT_AUTHENTICATION_REQUIRED') {
        setNeedsAuth(true);
        setRecentDeadline(0);
        clearForm();
      }
      const messages = {
        CURRENT_PASSWORD_INVALID: 'The current password could not be verified.',
        PASSWORD_REUSE: 'Choose a different password from your current password.',
        PASSWORD_COMPROMISED: 'Choose a less common password. This password is too common or appears in known breaches.',
        PASSWORD_POLICY_FAILED: 'Use 8–128 characters, with no control characters.',
        PASSWORD_CONFIRMATION_MISMATCH: 'Enter the same new password in both fields.',
        PASSWORD_SCREENING_UNAVAILABLE: 'Security screening is unavailable. Your password has not been confirmed as updated.',
        PASSWORD_LOGIN_THROTTLED: 'Too many password changes were attempted. Wait before trying again, or use account recovery.',
        PASSWORD_CREATION_BUSY: 'Password service is busy. Please retry shortly.',
        RECENT_AUTHENTICATION_REQUIRED: 'Sign in again before changing your password.',
        ACCOUNT_RESTRICTED: 'Password changes are unavailable for this account.',
      };
      if (code === 'CURRENT_PASSWORD_INVALID') setFieldErrors(value => ({ ...value, current: messages[code] }));
      else if (code === 'PASSWORD_REUSE' || code === 'PASSWORD_COMPROMISED' || code === 'PASSWORD_POLICY_FAILED') {
        setFieldErrors(value => ({ ...value, password: messages[code] }));
      } else if (code === 'PASSWORD_CONFIRMATION_MISMATCH') {
        setFieldErrors(value => ({ ...value, confirmation: messages[code] }));
      } else setFormError(messages[code] || 'Password update could not be confirmed. Please retry safely.');
    } finally {
      requestLock.current = false;
      setBusy(false);
    }
  };

  return (
    <section className="af-panel af-account-panel af-password-panel" aria-labelledby="af-password-title">
      <header className="af-password-heading">
        <span className="af-password-icon" aria-hidden="true"><LockKeyhole size={21} /></span>
        <div>
          <h2 id="af-password-title">Change password</h2>
          <p>Use your current password and recent authentication to make a change.</p>
        </div>
      </header>
      {loading && <p role="status">Checking password settings…</p>}
      {!loading && error && (
        <div className="af-account-feedback">
          <p role="alert">{error}</p>
          <button type="button" disabled={busy} onClick={() => {
            setLoading(true);
            setStatus(null);
            setError('');
            setRetry(value => value + 1);
          }}>Retry</button>
        </div>
      )}
      {!loading && !error && !passwordCreationEnabled && (
        <p>Password management is not available in this environment.</p>
      )}
      {!loading && !error && status?.configured === false && (
        <>
          <p>No password is configured for this account yet.</p>
          <Link className="af-primary" to="/create-password">Create password</Link>
        </>
      )}
      {!loading && !error && status?.configured === true && passwordRecoveryEnabled && (
        <>
          <p className="af-password-session-note">A successful change signs you out of this and other active sessions.</p>
          {needsAuth ? (
            <>
              <StatusMessage kind="info">For your security, sign in again before changing your password.</StatusMessage>
              <AuthError error={formError} />
              <AuthButton type="button" loading={busy} onClick={authenticateAgain}>Sign out and authenticate again</AuthButton>
            </>
          ) : !editing ? (
            <button type="button" className="af-primary" onClick={() => setEditing(true)}>Change password</button>
          ) : (
            <>
              <AuthError error={formError} />
              <form className="af-password-form" onSubmit={submitPasswordChange} noValidate>
                <AuthInput id="current-password" name="currentPassword" label="Current password"
                  type={currentShown ? 'text' : 'password'} autoComplete="current-password"
                  value={currentPassword} placeholder="Current password" autoCapitalize="none"
                  spellCheck={false} required disabled={busy}
                  error={fieldErrors.current}
                  onChange={event => {
                    setCurrentPassword(event.target.value);
                    setFieldErrors(value => ({ ...value, current: '' }));
                    setFormError('');
                  }}
                  suffix={<button type="button" className="zp-password-toggle"
                    aria-label={currentShown ? 'Hide current password' : 'Show current password'}
                    aria-pressed={currentShown} onClick={() => setCurrentShown(value => !value)} disabled={busy}>
                    {currentShown ? <EyeOff size={19} /> : <Eye size={19} />}
                  </button>} />
                {passwordRecoveryEnabled && <Link className="af-password-recovery-link" to="/forgot-password">Forgot current password?</Link>}
                <PasswordFields password={password} confirmation={confirmation}
                  passwordPlaceholder="New password" confirmationPlaceholder="Confirm password"
                  onPassword={value => {
                    setPassword(value);
                    setFieldErrors(errors => ({ ...errors, password: '' }));
                    setFormError('');
                  }}
                  onConfirmation={value => {
                    setConfirmation(value);
                    setFieldErrors(errors => ({ ...errors, confirmation: '' }));
                    setFormError('');
                  }}
                  touched={passwordTouched} onBlur={() => setPasswordTouched(true)}
                  disabled={busy} passwordError={fieldErrors.password}
                  confirmationError={fieldErrors.confirmation} />
                <div className="af-password-actions">
                  <AuthButton type="button" variant="secondary" disabled={busy} onClick={() => {
                    clearForm();
                    setFormError('');
                    setEditing(false);
                  }}>Cancel</AuthButton>
                  <AuthButton loading={busy}
                    disabled={!currentPassword || !feedback.lengthValid || !feedback.matches}>
                    Update password
                  </AuthButton>
                </div>
              </form>
            </>
          )}
        </>
      )}
      {!loading && !error && status?.configured === true && !passwordRecoveryEnabled && (
        <p>Password changes are not available in this environment.</p>
      )}
    </section>
  );
}

function MembershipSection({ membership, name, notify }) {
  const [downloading, setDownloading] = useState(false);
  const hasCapturedPayment = membership?.paymentStatus === 'CAPTURED'
    && Boolean(membership?.paidAt)
    && Boolean(membership?.paymentId || membership?.orderId);
  const amount = hasCapturedPayment ? formatAmount(membership.amountPaise, membership.currency) : null;
  const canDownloadReceipt = hasCapturedPayment && Boolean(amount);

  const downloadReceipt = async () => {
    if (!canDownloadReceipt || downloading) return;
    setDownloading(true);
    try {
      await downloadReceiptPdf(membership);
      notify?.('Payment receipt PDF downloaded');
    } catch (failure) {
      notify?.(failure?.message || 'Unable to download the payment receipt.');
    } finally {
      setDownloading(false);
    }
  };

  return (
    <section className="af-panel af-account-panel" aria-labelledby="af-membership-title">
      <h2 id="af-membership-title">Membership</h2>
      <div className="af-account-membership-summary">
        <AccountAvatar name={name} />
        <div>
          <strong>{name}</strong>
          <span>{membership?.tier || membership?.membershipType || 'Membership'}</span>
        </div>
        <span className={`af-account-status ${membership?.membershipStatus === 'ACTIVE' ? 'is-verified' : ''}`}>
          {membership?.membershipStatus || membership?.status || 'Status unavailable'}
        </span>
      </div>
      <dl className="af-account-details">
        <div>
          <dt>Affiliate ID</dt>
          <dd>{membership?.affiliateId || 'Not available'}</dd>
        </div>
        <div>
          <dt>Activated</dt>
          <dd>{dateLabel(membership?.activatedAt)}</dd>
        </div>
        <div>
          <dt>Payment</dt>
          <dd>
            {canDownloadReceipt
              ? `${amount} · paid ${dateLabel(membership.paidAt)}`
              : 'Captured payment details are unavailable.'}
          </dd>
        </div>
      </dl>
      <div className="af-account-actions">
        <button type="button" className="af-primary" disabled={!canDownloadReceipt || downloading} onClick={downloadReceipt}>
          <Download size={16} aria-hidden="true" />
          {downloading ? 'Preparing receipt…' : canDownloadReceipt ? 'Download receipt' : 'Receipt unavailable'}
        </button>
        <Link to="/welcome">View membership details</Link>
      </div>
    </section>
  );
}

export default function MyAccountPage() {
  const context = useOutletContext();
  const [searchParams] = useSearchParams();
  const requestedSection = searchParams.get('section') || 'profile';
  const activeSection = sections.some(([key]) => key === requestedSection) ? requestedSection : 'profile';

  return (
    <div className="af-account-page">
      <header className="af-page-heading af-account-page-heading">
        <h1>My account</h1>
        <p>Manage your profile, security, password and membership.</p>
      </header>
      <nav className="af-account-nav" aria-label="My Account sections">
        {sections.map(([key, label]) => (
          <Link
            key={key}
            to={key === 'profile' ? '/affiliate/account' : `/affiliate/account?section=${key}`}
            aria-current={activeSection === key ? 'page' : undefined}
          >
            {label}
          </Link>
        ))}
      </nav>
      <div className="af-account-content">
        {activeSection === 'profile' && (
          <ProfileSection onNameUpdated={context.updateApplicantName} />
        )}
        {activeSection === 'security' && <AccountSecurityPanel />}
        {activeSection === 'password' && <PasswordSection />}
        {activeSection === 'membership' && (
          <MembershipSection membership={context.membership} name={context.name} notify={context.notify} />
        )}
      </div>
    </div>
  );
}
