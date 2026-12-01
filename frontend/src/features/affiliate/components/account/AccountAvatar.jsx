import { UserRound } from 'lucide-react';

export default function AccountAvatar({ name = '' }) {
  const initial = name.trim().charAt(0).toUpperCase();

  return (
    <span className="af-account-avatar" aria-hidden="true">
      {initial || <UserRound size={25} />}
    </span>
  );
}
