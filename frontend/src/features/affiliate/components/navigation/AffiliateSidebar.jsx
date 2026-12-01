import { NavLink } from 'react-router-dom';
import { BadgeCheck } from 'lucide-react';
import { navigation } from '../../routes/navigation';

export default function AffiliateSidebar({ name, isActiveMember = false, onNavigate }) {
  return (
    <>
      <div className="af-welcome">
        <div className="af-avatar" aria-hidden="true">
          <svg
            width="80"
            height="80"
            viewBox="0 0 80 80"
            fill="none"
            xmlns="http://www.w3.org/2000/svg"
          >
            <circle cx="40" cy="40" r="40" fill="#ffffff" />
            <circle cx="40" cy="30" r="13" fill="#007c59" />
            <path
              d="M18 65.5C21.5 53.5 30 48 40 48C50 48 58.5 53.5 62 65.5C56.2 71.9 48.5 76 40 76C31.5 76 23.8 71.9 18 65.5Z"
              fill="#007c59"
            />
          </svg>
        </div>
        <span>Welcome back</span>
        <strong title={name}>{name}</strong>
        {isActiveMember && (
          <small>
            <BadgeCheck size={14} aria-hidden="true" /> Lifetime Member
          </small>
        )}
      </div>

      <nav aria-label="Affiliate navigation">
        {navigation.map(([path, label, Icon]) => (
          <NavLink key={path} to={`/affiliate${path ? '/' + path : ''}`} end onClick={onNavigate}>
            <Icon size={22} aria-hidden="true" />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="af-sidebar-note">
        A little inspiration.
        <br />
        <strong>A world of possibilities.</strong>
      </div>
    </>
  );
}
