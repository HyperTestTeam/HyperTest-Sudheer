import { useEffect, useRef, useState } from 'react';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import AffiliateHeader from '../components/navigation/AffiliateHeader';
import AffiliateSidebar from '../components/navigation/AffiliateSidebar';
import AffiliateFooter from '../components/navigation/AffiliateFooter';
import { navigation } from '../routes/navigation';
import API from '../../../Services/api';
import { hasActiveMembership, resolvePostAuthRoute } from '../../../utils/authRedirect';
import BrandLogo from '../../../Components/PublicLayout/BrandLogo';
import { initialNotifications } from '../mocks/catalog';
import Dialog from '../components/Dialog';
import WelcomeModal from '../components/onboarding/WelcomeModal';
import '../styles/affiliate.css';
import '../styles/refinement.css';
import '../styles/security.css';

export default function AffiliateLayout() {
  const navigate = useNavigate(); const location = useLocation();
  const [auth, setAuth] = useState(null); const [error, setError] = useState(''); const [retry, setRetry] = useState(0);
  const [menu, setMenu] = useState(false); const [panel, setPanel] = useState(''); const [search, setSearch] = useState('');
  const [notifications, setNotifications] = useState(initialNotifications); const [toast, setToast] = useState('');
  const [verificationState, setVerificationState] = useState(null);
  const [verificationReminderDismissed, setVerificationReminderDismissed] = useState(false);
  const [introReady, setIntroReady] = useState(false);
  const [onboard, setOnboard] = useState(null); const introChecked = useRef(null); const header = useRef(null); const sidebar = useRef(null); const main = useRef(null); const panelButton = useRef(null);
  useEffect(() => {
    let alive = true;
    async function check() {
      try {
        const {data:s} = await API.get('/auth/session'); if (!alive) return;
        if (!s?.authenticated) { setAuth(null); navigate('/login', {replace:true, state:{from:{pathname:location.pathname}}}); return; }
        if (!s.canAccessDashboard) { setAuth(null); const target = resolvePostAuthRoute(s.eligibleStep); navigate(target.startsWith('/affiliate') ? '/register?step=4' : target, {replace:true}); return; }
        const {data:membership} = await API.get('/applicants/me/membership'); if (!alive) return;
        if (!hasActiveMembership(membership)) { setAuth(null); navigate('/register?step=4', {replace:true}); return; }
        setAuth({session:s, membership}); setError('');
        API.get('/applicants/me/verification/status')
          .then(({ data }) => {
            if (!alive) return;
            setVerificationState(data);
            if (data?.mobile?.verified && data?.email?.verified) setVerificationReminderDismissed(false);
          })
          .catch(() => {
            if (alive) setVerificationState(null);
          });
        if (introChecked.current !== membership.affiliateId) {
          setIntroReady(false);
          introChecked.current = membership.affiliateId;
          try {
            const { data: claim } = await API.post('/applicants/me/promotions/daily/claim', {}, { timeout: 5000 });
            if (!alive) return;
            if (claim?.eligible) {
              const token = { token: claim.token, day: claim.day };
              const { data: authorization } = await API.post('/applicants/me/promotions/daily/authorize', token, { timeout: 5000 });
              if (!alive) return;
              if (authorization?.authorized && authorization.remainingDayMs > 0) {
                setOnboard(0);
                API.post('/applicants/me/promotions/daily/displayed', token, { timeout: 5000 }).catch(() => {});
              }
            }
          } catch {
            if (alive) setToast('Today’s welcome could not be confirmed. You can continue using your dashboard.');
          }
          if (alive) setIntroReady(true);
        }
      } catch (err) { if (!alive) return; setAuth(null); if ([401,403].includes(err.response?.status)) navigate(err.response.status === 401 ? '/login' : '/register?step=4', {replace:true}); else setError('Unable to confirm your membership. Check your connection and retry.'); }
    }
    check(); const interval = setInterval(check, 60000); const focus = () => check(); window.addEventListener('focus', focus); window.addEventListener('pageshow', focus);
    return () => { alive = false; clearInterval(interval); window.removeEventListener('focus', focus); window.removeEventListener('pageshow', focus); };
  }, [navigate, retry, location.pathname]);
  useEffect(() => { if (!toast) return; const id = setTimeout(() => setToast(''), 4000); return () => clearTimeout(id); }, [toast]);
  useEffect(() => {
    if (!panel) return;
    const outside = e => { if (!header.current?.contains(e.target)) setPanel(''); };
    const key = e => { if (e.key === 'Escape') { setPanel(''); panelButton.current?.focus(); } if (['ArrowDown','ArrowUp'].includes(e.key)) { const items = [...header.current.querySelectorAll('.af-popover a,.af-popover button')]; if (!items.length) return; e.preventDefault(); const next = items.indexOf(document.activeElement) + (e.key === 'ArrowDown' ? 1 : -1); items[(next+items.length)%items.length]?.focus(); } };
    document.addEventListener('pointerdown', outside); document.addEventListener('keydown', key);
    return () => { document.removeEventListener('pointerdown', outside); document.removeEventListener('keydown', key); };
  }, [panel]);
  const dismissIntro = () => setOnboard(null);
  const copyText = async text => { try { await navigator.clipboard.writeText(text); setToast('Copied to clipboard'); } catch {setToast('Copy unavailable. Select and copy the link from its preview.');} };
  const logout = async () => { try { await API.post('/auth/logout', {}); ['zaylopeToken','zaylopeUserName','zaylopeEmail'].forEach(k => sessionStorage.removeItem(k)); setAuth(null); setVerificationState(null); navigate('/login',{replace:true}); } catch { setToast('Sign out failed. Please retry when connected.'); } };
  const togglePanel = (name, event) => { panelButton.current = event.currentTarget; setPanel(panel === name ? '' : name); };
  const go = () => {setMenu(false);setPanel('');setSearch(''); requestAnimationFrame(() => main.current?.focus());};
  if (!auth) return <div className="af-gate"><BrandLogo/><h1>{error ? 'We couldn’t verify your membership' : 'Opening your affiliate space…'}</h1><p role="status">{error || 'Checking your secure session and active membership.'}</p>{error && <button onClick={() => setRetry(retry+1)}>Retry</button>}<Link to="/login">Back to login</Link></div>;
  const name = auth.membership.applicantName || auth.session.fullName || 'Member'; const unread = notifications.filter(n => !n.read).length;
  const nav = <AffiliateSidebar name={name} isActiveMember={auth.membership?.membershipStatus === 'ACTIVE'} onNavigate={go}/>;
  const shouldRemind = verificationState && (!verificationState.mobile?.verified || !verificationState.email?.verified);
  const updateApplicantName = fullName => setAuth(current => current ? {
    ...current,
    session: { ...current.session, fullName },
    membership: { ...current.membership, applicantName: fullName },
  } : current);
  const outletContext = {
    ...auth,
    name,
    updateApplicantName,
    notifications,
    setNotifications,
    copyText,
    notify: setToast,
    verificationState,
    setVerificationState,
    logout,
    modalBlocked: !introReady || onboard !== null || menu || Boolean(panel),
    replayIntroduction: () => {
      setPanel('');
      setMenu(false);
      setOnboard(0);
    },
  };
  return (
    <div className="af-app">
      <a className="af-skip" href="#affiliate-main">Skip to content</a>
      <AffiliateHeader
        headerRef={header}
        {...{ name, setMenu, search, setSearch, panel, setPanel, navigate, go, togglePanel, unread, notifications, setNotifications, logout }}
      />
      <div className="af-dashboard-scroll">
        <div className="af-dashboard-body">
          <aside
            className="af-sidebar"
            ref={node => {
              sidebar.current = node;
              if (node) {
                try {
                  node.scrollTop = Number(sessionStorage.getItem('af-sidebar-scroll') || 0);
                } catch {
                  /* Optional preference. */
                }
              }
            }}
            onScroll={event => {
              try {
                sessionStorage.setItem('af-sidebar-scroll', String(event.currentTarget.scrollTop));
              } catch {
                /* Optional UI preference. */
              }
            }}
          >
            {nav}
          </aside>
          {menu && (
            <Dialog title="Explore ZayloPe" onClose={() => setMenu(false)}>
              <div className="af-drawer">{nav}</div>
            </Dialog>
          )}
          <main id="affiliate-main" className="af-main" tabIndex={-1} ref={main}>
            <div className="af-page-content">
              {shouldRemind && !verificationReminderDismissed && (
                <aside className="af-verification-reminder" role="status">
                  <p>One of your contact methods is still unverified. Verify it from Account Security when ready.</p>
                  <Link to="/affiliate/account?section=security">Review security</Link>
                  <button
                    type="button"
                    aria-label="Dismiss contact verification reminder"
                    onClick={() => setVerificationReminderDismissed(true)}
                  >
                    Dismiss
                  </button>
                </aside>
              )}
              <Outlet key={location.pathname} context={outletContext} />
            </div>
          </main>
        </div>
        <div className="af-shared-footer"><AffiliateFooter /></div>
      </div>
      <nav className="af-bottom" aria-label="Quick navigation">
        {['', 'store', 'converter', 'activity', 'account']
          .map(path => navigation.find(([route]) => route === path))
          .map(([path, label, Icon]) => (
            <NavLink
              end
              to={`/affiliate${path ? `/${path}` : ''}`}
              key={path}
              onClick={go}
            >
              <Icon size={20} />
              <span>
                {path === 'converter'
                  ? 'Create Link'
                  : path === 'account'
                    ? 'Profile'
                    : label.replace('My ', '').replace('Zaylo ', '')}
              </span>
            </NavLink>
          ))}
      </nav>
      {toast && <div role="status" className="af-toast">{toast}</div>}
      {onboard !== null && <WelcomeModal onClose={dismissIntro} />}
    </div>
  );
}
