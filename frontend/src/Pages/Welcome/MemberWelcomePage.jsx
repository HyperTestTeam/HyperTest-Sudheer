import { DigitalMembershipCard, AccountOverview } from './MembershipComponents';
import { AuthSuccess } from '../../Components/Auth/AuthComponents';
import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  ArrowRight,
  Check,
  Download,
  Info,
  Sparkles,
  User,
} from 'lucide-react';
import API from '../../Services/api';
import AuthLayout from '../../Components/Auth/AuthLayout';
import { AuthButton, AuthError, LoadingState } from '../../Components/Auth/AuthComponents';
import { resolvePostAuthRoute } from '../../utils/authRedirect';
import { downloadReceiptPdf } from '../../utils/receiptPdf';
import './MemberWelcomePage.css';

function formatActivationDate(isoString) {
  if (!isoString) return null;
  try {
    return new Intl.DateTimeFormat('en-IN', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
      timeZone: 'Asia/Kolkata',
    }).format(new Date(isoString));
  } catch {
    return null;
  }
}

export default function MemberWelcomePage() {
  const navigate = useNavigate();
  const location = useLocation();

  const [animateCheck] = useState(() => Boolean(location.state?.justAuthenticated));
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [membership, setMembership] = useState(null);
  const [showAccount, setShowAccount] = useState(false);
  const [isDownloadingReceipt, setIsDownloadingReceipt] = useState(false);
  const [receiptDownloaded, setReceiptDownloaded] = useState(false);
  const [receiptError, setReceiptError] = useState('');
  const [copiedId, setCopiedId] = useState(false);
  const [copiedLink, setCopiedLink] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);

  // Clear one-shot login entrance animation state so browser refresh stays calm
  useEffect(() => {
    if (location.state?.justAuthenticated) {
      navigate(location.pathname, { replace: true, state: {} });
    }
  }, [location.pathname, location.state, navigate]);

  const fetchAuthenticatedMembership = async () => {
    setLoading(true);
    setLoadError('');
    try {
      const sessionRes = await API.get('/auth/session');
      const sessionData = sessionRes?.data;

      if (!sessionData?.authenticated || sessionData?.sessionState !== 'ACTIVE') {
        navigate('/login', { replace: true });
        return;
      }

      if (!sessionData.canAccessDashboard) {
        navigate(resolvePostAuthRoute(sessionData.eligibleStep), { replace: true });
        return;
      }

      const memberRes = await API.get('/applicants/me/membership');
      const memberData = memberRes?.data;
      if (!memberData?.affiliateId || memberData.membershipStatus !== 'ACTIVE') {
        navigate('/register?step=4', { replace: true });
        return;
      }
      setMembership(memberData);
    } catch (err) {
      const status = err.response?.status;
      if (status === 401) {
        navigate('/login', { replace: true });
        return;
      }
      if (status === 403) {
        navigate('/register?step=4', { replace: true });
        return;
      }
      setLoadError(
        err.response?.data?.detail ||
          'Unable to verify your membership details right now. Please check your connection and retry.'
      );
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    let active = true;
    async function loadOnMount() {
      try {
        const sessionRes = await API.get('/auth/session');
        if (!active) return;
        const sessionData = sessionRes?.data;

        if (!sessionData?.authenticated || sessionData?.sessionState !== 'ACTIVE') {
          navigate('/login', { replace: true });
          return;
        }
        if (!sessionData.canAccessDashboard) {
          navigate(resolvePostAuthRoute(sessionData.eligibleStep), { replace: true });
          return;
        }

        const memberRes = await API.get('/applicants/me/membership');
        if (!active) return;
        if (!memberRes?.data?.affiliateId || memberRes.data.membershipStatus !== 'ACTIVE') {
          navigate('/register?step=4', { replace: true });
          return;
        }
        setMembership(memberRes.data);
      } catch (err) {
        if (!active) return;
        const status = err.response?.status;
        if (status === 401) {
          navigate('/login', { replace: true });
          return;
        }
        if (status === 403) {
          navigate('/register?step=4', { replace: true });
          return;
        }
        setLoadError(
          err.response?.data?.detail ||
            'Unable to verify your membership details right now. Please check your connection and retry.'
        );
      } finally {
        if (active) setLoading(false);
      }
    }

    loadOnMount();
    return () => {
      active = false;
    };
  }, [navigate]);

  const handleCopyAffiliateId = async () => {
    if (!membership?.affiliateId) return;
    try {
      await navigator.clipboard.writeText(membership.affiliateId);
      setCopiedId(true);
      setTimeout(() => setCopiedId(false), 2000);
    } catch {
      // Clipboard blocked in restricted browser contexts
    }
  };

  const handleCopyReferralLink = async () => {
    const link =
      membership?.referralUrl ||
      (membership?.referralCode
        ? `${window.location.origin}/register?ref=${membership.referralCode}`
        : '');
    if (!link) return;
    try {
      await navigator.clipboard.writeText(link);
      setCopiedLink(true);
      setTimeout(() => setCopiedLink(false), 2000);
    } catch {
      // Clipboard blocked in restricted browser contexts
    }
  };

  const handleLogout = async () => {
    if (loggingOut) return;
    setLoggingOut(true);
    try {
      await API.post('/auth/logout', {});
      sessionStorage.removeItem('zaylopeToken');
      sessionStorage.removeItem('zaylopeUserName');
      sessionStorage.removeItem('zaylopeEmail');
      setMembership(null);
      navigate('/login', { replace: true });
    } catch {
      setLoadError('Unable to sign out. Please check your connection and try again.');
    } finally {
      setLoggingOut(false);
    }
  };

  const displayName = membership?.applicantName?.trim() || 'Member';
  const formattedDate = formatActivationDate(membership?.activatedAt);
  const referralUrl =
    membership?.referralUrl ||
    (membership?.referralCode
      ? `${window.location.origin}/register?ref=${membership.referralCode}`
      : '');
  const hasReceiptData = Boolean(membership?.paymentId || membership?.orderId);

  const handleDownloadReceipt = async () => {
    if (!hasReceiptData || isDownloadingReceipt) return;
    setIsDownloadingReceipt(true);
    setReceiptError('');
    setReceiptDownloaded(false);
    try {
      await downloadReceiptPdf(membership);
      setReceiptDownloaded(true);
      setTimeout(() => setReceiptDownloaded(false), 3000);
    } catch (err) {
      setReceiptError(err?.message || 'Unable to download receipt PDF. Please try again.');
    } finally {
      setIsDownloadingReceipt(false);
    }
  };

  return (
    <AuthLayout cardSize="status" showBrandLogo={true}>
      {loading ? (
        <LoadingState message="Verifying your ZayloPe membership…" />
      ) : loadError ? (
        <div className="zp-welcome-error-box">
          <AuthError error={loadError} title="Unable to load membership" />
          <div className="zp-welcome-error-actions">
            <AuthButton type="button" variant="primary" onClick={fetchAuthenticatedMembership}>
              Retry
            </AuthButton>
            <AuthButton type="button" variant="secondary" loading={loggingOut} onClick={handleLogout}>
              Log out
            </AuthButton>
          </div>
        </div>
      ) : membership ? (
        <div className="zp-welcome-view" data-testid="member-welcome-page">
          <AuthSuccess animate={animateCheck} />

          <div className="zp-welcome-pill">
            <Sparkles size={14} strokeWidth={2.2} aria-hidden="true" />
            <span>Lifetime Membership Active</span>
          </div>

          <div className="zp-welcome-header">
            <h1 className="zp-welcome-title">Welcome back, {displayName}!</h1>
            <p className="zp-welcome-subtitle">
              You&apos;ve successfully logged in to your ZayloPe account.
            </p>
          </div>

          {/* Premium Forest-Green Membership Card */}
          <DigitalMembershipCard
            membership={membership}
            displayName={displayName}
            formattedDate={formattedDate}
            copiedId={copiedId}
            handleCopyAffiliateId={handleCopyAffiliateId}
          />

          {/* Full-width Primary CTA */}
          <Link to="/affiliate" className="zp-welcome-primary-cta">
            <span>Go to affiliate dashboard</span>
            <ArrowRight size={18} strokeWidth={2.2} aria-hidden="true" />
          </Link>

          {/* Two Equal Secondary Action Cards */}
          <div className="zp-welcome-secondary-grid">
            <button
              type="button"
              className={`zp-welcome-secondary-card ${receiptDownloaded ? 'is-success' : ''}`}
              onClick={handleDownloadReceipt}
              disabled={!hasReceiptData || isDownloadingReceipt}
              aria-busy={isDownloadingReceipt}
              title={!hasReceiptData ? 'Verified payment receipt is not yet available' : undefined}
            >
              {receiptDownloaded ? (
                <Check size={18} strokeWidth={2.2} aria-hidden="true" />
              ) : (
                <Download size={18} strokeWidth={2} aria-hidden="true" />
              )}
              <span>
                {isDownloadingReceipt
                  ? 'Preparing PDF…'
                  : receiptDownloaded
                    ? 'Receipt Downloaded'
                    : hasReceiptData
                      ? 'Download Receipt'
                      : 'Receipt Pending'}
              </span>
            </button>

            <button
              type="button"
              className={`zp-welcome-secondary-card ${showAccount ? 'is-active' : ''}`}
              aria-expanded={showAccount}
              aria-controls="account-overview"
              onClick={() => setShowAccount((prev) => !prev)}
            >
              <User size={18} strokeWidth={2} aria-hidden="true" />
              <span>My Account</span>
            </button>
          </div>

          {receiptError && (
            <div className="zp-welcome-inline-error" role="alert">
              {receiptError}
            </div>
          )}

          {showAccount && (
            <AccountOverview
              membership={membership}
              referralUrl={referralUrl}
              copiedLink={copiedLink}
              handleCopyReferralLink={handleCopyReferralLink}
            />
          )}

          {/* Compact Preview Availability Notice */}
          <div className="zp-welcome-dashboard-note" role="note">
            <Info size={16} strokeWidth={2} className="zp-welcome-note-icon" aria-hidden="true" />
            <p>
              <strong>Dashboard preview ready:</strong> Explore product discovery now; live catalog,
              commissions and payouts require integration.
            </p>
          </div>
        </div>
      ) : null}
    </AuthLayout>
  );
}
