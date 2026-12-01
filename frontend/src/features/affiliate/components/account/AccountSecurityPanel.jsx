import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import API from '../../../../Services/api';
import OtpInput from '../../../../Pages/Register/components/OtpInput';
import { retryDeadline } from '../../../../utils/loginCooldown';
import '../../styles/security.css';

const channelLabels = { mobile: 'Mobile number', email: 'Email address' };
const activeStatuses = new Set(['ACTIVE', 'PENDING_DELIVERY']);

function deadlineFromServer(serverTime, value) {
  const serverMs = Date.parse(serverTime);
  const targetMs = Date.parse(value);
  return Number.isFinite(serverMs) && Number.isFinite(targetMs)
    ? Date.now() + targetMs - serverMs
    : null;
}

function resumeChallenge(status) {
  if (!status) return null;
  const channels = ['mobile', 'email']
    .map(channel => {
      const state = status[channel];
      if (!state || state.verified || !activeStatuses.has(state.challengeStatus)) return null;
      const expiresAt = deadlineFromServer(status.serverTime, state.expiresAt);
      if (!Number.isFinite(expiresAt) || expiresAt <= Date.now()) return null;
      return {
        channel,
        expiresAt,
        resendAt: deadlineFromServer(status.serverTime, state.resendAvailableAt) || 0,
        maskedDestination: state.maskedDestination,
      };
    })
    .filter(Boolean)
    .sort((left, right) => right.resendAt - left.resendAt);
  return channels[0] || null;
}

export default function AccountSecurityPanel() {
  const context = useOutletContext();
  const navigate = useNavigate();
  const [verification, setVerification] = useState(context.verificationState || null);
  const [challenge, setChallenge] = useState(() => resumeChallenge(context.verificationState));
  const [digits, setDigits] = useState(Array(6).fill(''));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [requiresRecentAuth, setRequiresRecentAuth] = useState(false);
  const [now, setNow] = useState(Date.now);
  const [loading, setLoading] = useState(!context.verificationState);
  const [statusLoadFailed, setStatusLoadFailed] = useState(false);
  const alive = useRef(true);
  const requestLock = useRef(false);

  const setParentVerificationState = context.setVerificationState;
  const refreshVerification = useCallback(async () => {
    try {
      const { data } = await API.get('/applicants/me/verification/status');
      if (typeof data?.mobile?.verified !== 'boolean' || typeof data?.email?.verified !== 'boolean') {
        throw new Error('Verification status response was incomplete.');
      }
      if (alive.current) {
        setVerification(data);
        setParentVerificationState?.(data);
        setChallenge(resumeChallenge(data));
        setStatusLoadFailed(false);
      }
      return data;
    } catch (failure) {
      if (alive.current) setStatusLoadFailed(true);
      throw failure;
    }
  }, [setParentVerificationState]);

  useEffect(() => {
    alive.current = true;
    const interval = setInterval(() => setNow(Date.now()), 1000);
    refreshVerification()
      .catch(() => {
        if (alive.current) setError('Contact verification status could not be loaded. Retry to check again.');
      })
      .finally(() => {
        if (alive.current) setLoading(false);
      });
    return () => {
      alive.current = false;
      clearInterval(interval);
    };
  }, [refreshVerification]);

  const chooseChallenge = channel => {
    const channelState = verification?.[channel];
    if (!channelState || channelState.verified || !activeStatuses.has(channelState.challengeStatus)) return false;
    const expiresAt = deadlineFromServer(verification.serverTime, channelState.expiresAt);
    if (!Number.isFinite(expiresAt) || expiresAt <= Date.now()) return false;
    setDigits(Array(6).fill(''));
    setError('');
    setNotice('');
    setChallenge({
      channel,
      expiresAt,
      resendAt: deadlineFromServer(verification.serverTime, channelState.resendAvailableAt) || 0,
      maskedDestination: channelState.maskedDestination,
    });
    return true;
  };

  const sendCode = async channel => {
    const channelState = verification?.[channel];
    if (requestLock.current || busy || requiresRecentAuth || !channelState || channelState.verified) return;
    const retryAt = Math.max(
      deadlineFromServer(verification.serverTime, channelState.resendAvailableAt) || 0,
      deadlineFromServer(verification.serverTime, channelState.lockedUntil) || 0,
    );
    if (retryAt > Date.now()) {
      chooseChallenge(channel);
      return;
    }
    requestLock.current = true;
    setBusy(true);
    setError('');
    setNotice('');
    let deliveryConfirmed = false;
    try {
      const { data } = await API.post(`/applicants/me/verification/${channel}/send`);
      deliveryConfirmed = true;
      const expiresAt = deadlineFromServer(data.serverTime, data.expiresAt);
      const resendAt = deadlineFromServer(data.serverTime, data.resendAvailableAt);
      if (!Number.isFinite(expiresAt) || !Number.isFinite(resendAt) || !data.maskedDestination) {
        throw new Error('Verification response was incomplete.');
      }
      if (alive.current) {
        setDigits(Array(6).fill(''));
        setChallenge({ channel, expiresAt, resendAt, maskedDestination: data.maskedDestination });
        setNotice(`A verification code was sent to ${data.maskedDestination}.`);
        await refreshVerification();
        setChallenge({ channel, expiresAt, resendAt, maskedDestination: data.maskedDestination });
      }
    } catch (failure) {
      if (!alive.current) return;
      if (failure.response?.data?.code === 'CONTACT_REAUTHENTICATION_REQUIRED') {
        setRequiresRecentAuth(true);
        setError('For your security, sign in again before verifying another contact.');
      } else if (failure.response?.status === 429) {
        const retryAt = retryDeadline(failure.response.data, failure.response.headers);
        setChallenge(previous => previous?.channel === channel ? { ...previous, resendAt: retryAt } : previous);
        setError('Verification is temporarily limited. Wait for the cooldown before retrying.');
      } else if (failure.response?.data?.code?.startsWith('VERIFICATION_DELIVERY_')) {
        setError('Code delivery is temporarily unavailable. Please try again later.');
      } else {
        setError(deliveryConfirmed
          ? 'The code was sent, but verification status could not be refreshed. You can enter the code or retry the status check.'
          : 'A verification code could not be sent. Please retry.');
      }
    } finally {
      requestLock.current = false;
      if (alive.current) setBusy(false);
    }
  };

  const verifyCode = async event => {
    event.preventDefault();
    if (requestLock.current || busy || requiresRecentAuth || !challenge
      || challenge.expiresAt <= now || digits.some(digit => !/^\d$/.test(digit))) return;
    requestLock.current = true;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await API.post(`/applicants/me/verification/${challenge.channel}/verify`, { code: digits.join('') });
      if (alive.current) {
        setDigits(Array(6).fill(''));
        setChallenge(null);
        setNotice(`${channelLabels[challenge.channel]} verified.`);
        try {
          await refreshVerification();
        } catch {
          setError('The contact was verified, but its status could not be refreshed. Retry the status check.');
        }
      }
    } catch (failure) {
      if (!alive.current) return;
      if (failure.response?.data?.code === 'CONTACT_REAUTHENTICATION_REQUIRED') {
        setRequiresRecentAuth(true);
        setError('For your security, sign in again before verifying another contact.');
      } else if (failure.response?.status === 429) {
        setError('Verification is temporarily limited. Wait before trying again.');
      } else if (failure.response?.data?.code === 'OTP_ATTEMPTS_EXCEEDED') {
        setError('Too many incorrect codes. Request a new code after the cooldown.');
      } else {
        setError('That code is incorrect, expired or no longer usable. Check the latest code or request another.');
      }
    } finally {
      requestLock.current = false;
      if (alive.current) setBusy(false);
    }
  };

  const startSignInAgain = async () => {
    if (context.logout) {
      await context.logout();
      return;
    }
    navigate('/login', { replace: true });
  };

  const verifiedCount = Number(Boolean(verification?.mobile?.verified))
    + Number(Boolean(verification?.email?.verified));
  const secondsUntil = value => Math.max(0, Math.ceil((value - now) / 1000));
  const formatCountdown = seconds => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;

  return (
    <section className="af-panel af-security-panel" aria-labelledby="af-security-title">
      <h2 id="af-security-title">Account security</h2>
      <p>Only verified contacts can be used for sign-in or account recovery. Verify each contact separately.</p>
      <div className="af-security-progress">
        <label htmlFor="af-contact-progress">{verifiedCount} of 2 contacts verified</label>
        <progress id="af-contact-progress" max="2" value={verifiedCount} />
      </div>

      {loading && <p role="status">Checking contact verification…</p>}
      {!loading && verification && (
        <div className="af-security-channels">
          {['email', 'mobile'].map(channel => {
            const state = verification[channel];
            const resumable = activeStatuses.has(state.challengeStatus)
              && deadlineFromServer(verification.serverTime, state.expiresAt) > now;
            const cooldown = Math.max(
              secondsUntil(deadlineFromServer(verification.serverTime, state.resendAvailableAt) || 0),
              secondsUntil(deadlineFromServer(verification.serverTime, state.lockedUntil) || 0),
            );
            return (
              <div className="af-security-channel" key={channel}>
                <div className="af-security-contact">
                  <h3>{channelLabels[channel]}</h3>
                  <p>{state.maskedDestination}</p>
                  <span className={state.verified ? 'is-verified' : 'is-unverified'}>
                    {state.verified ? 'Verified' : 'Not verified'}
                  </span>
                  {!state.enabled && !state.verified && <small>Code delivery is unavailable.</small>}
                </div>
                {!state.verified && (
                  <button
                    type="button"
                    className="af-primary"
                    disabled={busy || requiresRecentAuth || !state.enabled || (!resumable && cooldown > 0)}
                    onClick={() => (resumable ? chooseChallenge(channel) : sendCode(channel))}
                  >
                    {resumable ? 'Enter code' : cooldown > 0 ? `Try again in ${formatCountdown(cooldown)}` : 'Verify now'}
                  </button>
                )}
              </div>
            );
          })}
        </div>
      )}

      {challenge && (
        <form className="af-security-otp" onSubmit={verifyCode} noValidate>
          <p>Enter the 6-digit code sent to <strong>{challenge.maskedDestination}</strong>.</p>
          <OtpInput
            channel={challenge.channel === 'email' ? 'Email' : 'Mobile'}
            value={digits}
            onChange={value => {
              setDigits(value);
              if (error) setError('');
            }}
            disabled={busy || requiresRecentAuth || challenge.expiresAt <= now}
            hasError={Boolean(error)}
          />
          <div className="af-security-timing">
            <span>
              {challenge.expiresAt <= now
                ? 'This code has expired.'
                : `Code expires in ${formatCountdown(secondsUntil(challenge.expiresAt))}`}
            </span>
            <button
              type="button"
              disabled={busy || requiresRecentAuth || secondsUntil(challenge.resendAt) > 0}
              onClick={() => sendCode(challenge.channel)}
            >
              {secondsUntil(challenge.resendAt) > 0
                ? `Resend in ${formatCountdown(secondsUntil(challenge.resendAt))}`
                : 'Resend code'}
            </button>
          </div>
          <button
            type="submit"
            className="af-primary"
            disabled={busy || requiresRecentAuth || challenge.expiresAt <= now || digits.some(digit => !/^\d$/.test(digit))}
          >
            {busy ? 'Verifying…' : 'Verify contact'}
          </button>
        </form>
      )}
      {error && <p className="af-security-error" role="alert">{error}</p>}
      {notice && <p className="af-security-notice" role="status">{notice}</p>}
      {requiresRecentAuth && <button type="button" className="af-security-reauth" onClick={startSignInAgain}>Sign in again</button>}
      {!loading && statusLoadFailed && <button type="button" onClick={() => {
        setLoading(true);
        setError('');
        refreshVerification().catch(() => setError('Contact verification status could not be loaded. Retry to check again.'))
          .finally(() => setLoading(false));
      }}>Retry status check</button>}
    </section>
  );
}
