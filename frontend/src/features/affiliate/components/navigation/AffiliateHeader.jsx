import { Link } from 'react-router-dom';
import {
  Bell,
  CalendarClock,
  CheckCheck,
  ChevronDown,
  CreditCard,
  Download,
  HelpCircle,
  Link2,
  LogOut,
  Menu,
  Search,
  UserRound,
  Wallet,
  X,
} from 'lucide-react';
import BrandLogo from '../../../../Components/PublicLayout/BrandLogo';
import { products } from '../../mocks/catalog';
import {
  calculateTotalEarningsPaise,
  formatInrFromPaise,
  getInitialEarningsSummary,
} from '../../services/earningsSummary';

export default function AffiliateHeader({
  headerRef,
  name = 'Member',
  setMenu,
  search,
  setSearch,
  panel,
  setPanel,
  navigate,
  go,
  togglePanel,
  unread,
  notifications,
  setNotifications,
  logout,
}) {
  const initial = (name || 'M').trim().charAt(0).toUpperCase();
  const earningsSummary = getInitialEarningsSummary();
  const totalEarningsFormatted = formatInrFromPaise(calculateTotalEarningsPaise(earningsSummary));
  const matchingProducts = search
    ? products.filter((p) => p.name.toLowerCase().includes(search.toLowerCase()))
    : [];

  return (
    <header className="af-header" ref={headerRef}>
      <button
        type="button"
        className="af-menu-toggle"
        aria-label="Open navigation"
        onClick={() => setMenu(true)}
      >
        <Menu size={20} aria-hidden="true" />
      </button>

      <BrandLogo />

      <div className="af-search">
        <Search size={18} aria-hidden="true" />
        <input
          aria-label="Search Zaylo products"
          placeholder="Search Zaylo products"
          value={search}
          onChange={(e) => {
            setSearch(e.target.value);
            setPanel('search');
          }}
          onFocus={() => {
            if (search) setPanel('search');
          }}
          onKeyDown={(e) => {
            if (e.key === 'Enter') {
              navigate(`/affiliate/store?q=${encodeURIComponent(search)}`);
              go();
            }
          }}
        />
        {search && (
          <button
            type="button"
            className="af-search-clear"
            aria-label="Clear search"
            onClick={() => setSearch('')}
          >
            <X size={16} aria-hidden="true" />
          </button>
        )}
        {panel === 'search' && search && (
          <div className="af-popover af-popover-search" role="listbox" aria-label="Product suggestions">
            {matchingProducts.length > 0 ? (
              matchingProducts.map((p) => (
                <Link key={p.id} to={`/affiliate/store?product=${p.id}`} onClick={go}>
                  {p.name}
                </Link>
              ))
            ) : (
              <p className="af-popover-empty">No Zaylo products found.</p>
            )}
          </div>
        )}
      </div>

      <Link className="af-quick" to="/affiliate/converter" onClick={go}>
        <Link2 size={17} aria-hidden="true" />
        <span>Create a link</span>
      </Link>

      <div className="af-header-action af-header-earnings">
        <button
          type="button"
          className="af-header-pill-btn af-earnings-trigger"
          aria-label="Earnings summary"
          aria-expanded={panel === 'earnings'}
          onClick={(e) => togglePanel('earnings', e)}
        >
          <Wallet size={18} color="#007c59" aria-hidden="true" />
          <span>Earnings</span>
          <strong className="af-earnings-total">{totalEarningsFormatted}</strong>
          <ChevronDown size={15} className="af-chevron" aria-hidden="true" />
        </button>
        {panel === 'earnings' && (
          <div className="af-popover af-popover-earnings">
            <div className="af-earnings-row">
              <span className="af-earnings-label">
                <Download size={16} color="#4285F4" aria-hidden="true" />
                <span>Redeemed</span>
              </span>
              <strong>{formatInrFromPaise(earningsSummary.redeemedPaise)}</strong>
            </div>
            <div className="af-earnings-row">
              <span className="af-earnings-label">
                <CheckCheck size={16} color="#00A86B" aria-hidden="true" />
                <span>Approved</span>
              </span>
              <strong>{formatInrFromPaise(earningsSummary.approvedPaise)}</strong>
            </div>
            <div className="af-earnings-row">
              <span className="af-earnings-label">
                <CalendarClock size={16} color="#F06475" aria-hidden="true" />
                <span>Pending</span>
              </span>
              <strong>{formatInrFromPaise(earningsSummary.pendingPaise)}</strong>
            </div>
          </div>
        )}
      </div>

      <div className="af-header-action af-header-notifications">
        <button
          type="button"
          className="af-bell-btn"
          aria-label={`Notifications, ${unread} unread`}
          aria-expanded={panel === 'notifications'}
          onClick={(e) => togglePanel('notifications', e)}
        >
          <Bell size={19} aria-hidden="true" />
          {unread > 0 && <sup className="af-bell-badge">{unread}</sup>}
        </button>
        {panel === 'notifications' && (
          <div className="af-popover af-popover-notifications">
            <div className="af-popover-head">
              <h3>Notifications</h3>
              {unread > 0 && (
                <button
                  type="button"
                  className="af-mark-read-btn"
                  onClick={() => setNotifications((list) => list.map((item) => ({ ...item, read: true })))}
                >
                  <CheckCheck size={14} aria-hidden="true" />
                  <span>Mark all read</span>
                </button>
              )}
            </div>
            {notifications.length > 0 ? (
              <div className="af-notif-list">
                {notifications.slice(0, 4).map((n) => (
                  <button
                    key={n.id}
                    type="button"
                    className={`af-notif-item ${n.read ? 'is-read' : 'is-unread'}`}
                    onClick={() =>
                      setNotifications((list) =>
                        list.map((item) => (item.id === n.id ? { ...item, read: true } : item))
                      )
                    }
                  >
                    {!n.read && <span className="af-notif-dot" aria-hidden="true" />}
                    <span>{n.title}</span>
                  </button>
                ))}
              </div>
            ) : (
              <p className="af-popover-empty">You&apos;re all caught up.</p>
            )}
            <Link className="af-popover-footer-link" to="/affiliate/notifications" onClick={go}>
              View all notifications →
            </Link>
          </div>
        )}
      </div>

      <div className="af-header-action af-header-profile">
        <button
          type="button"
          className="af-header-pill-btn af-profile-trigger"
          aria-label="Profile menu"
          aria-expanded={panel === 'profile'}
          onClick={(e) => togglePanel('profile', e)}
        >
          <span className="af-header-avatar" aria-hidden="true">
            {initial}
          </span>
          <span className="af-profile-label">Profile</span>
          <ChevronDown size={15} className="af-chevron" aria-hidden="true" />
        </button>
        {panel === 'profile' && (
          <div className="af-popover af-popover-profile">
            <div className="af-profile-summary">
              <div className="af-header-avatar is-lg" aria-hidden="true">
                {initial}
              </div>
              <div className="af-profile-meta">
                <strong>{name}</strong>
                <span>Verified Lifetime Member</span>
              </div>
            </div>
            <div className="af-menu-divider" />
            <Link className="af-menu-row" to="/affiliate/account" onClick={go}>
              <UserRound size={17} aria-hidden="true" />
              <span>My Account</span>
            </Link>
            <Link className="af-menu-row" to="/welcome" onClick={go}>
              <CreditCard size={17} aria-hidden="true" />
              <span>My Membership</span>
            </Link>
            <Link className="af-menu-row" to="/affiliate/support" onClick={go}>
              <HelpCircle size={17} aria-hidden="true" />
              <span>Help &amp; Support</span>
            </Link>
            <div className="af-menu-divider" />
            <button
              type="button"
              className="af-menu-row is-danger"
              onClick={() => {
                go();
                logout();
              }}
            >
              <LogOut size={17} aria-hidden="true" />
              <span>Sign Out</span>
            </button>
          </div>
        )}
      </div>
    </header>
  );
}
