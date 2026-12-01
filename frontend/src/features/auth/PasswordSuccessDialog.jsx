import { useEffect, useRef } from 'react';
import Dialog from '../affiliate/components/Dialog';
import { AuthSuccess, AuthButton, AuthError } from '../../Components/Auth/AuthComponents';
import '../../Pages/CreatePassword/CreatePassword.css';

export default function PasswordSuccessDialog({ title, description, onContinue, error }) {
  const callback = useRef(onContinue);
  useEffect(() => { callback.current = onContinue; }, [onContinue]);
  useEffect(() => { const timer = setTimeout(() => callback.current(), 1300); return () => clearTimeout(timer); }, []);
  return <Dialog title={title} className="zp-password-success" onClose={onContinue}>
    <AuthSuccess/><p>{description}</p><AuthError error={error}/><AuthButton type="button" onClick={onContinue}>Continue</AuthButton>
  </Dialog>;
}
