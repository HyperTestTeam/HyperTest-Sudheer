import { useState } from 'react';
import { Eye, EyeOff } from 'lucide-react';
import { AuthInput } from '../../Components/Auth/AuthComponents';
import { passwordFeedback } from './passwordCreation';

export default function PasswordFields({ password, confirmation, onPassword, onConfirmation, disabled = false,
  touched = false, onBlur, inputRef, passwordId = 'new-password', confirmationId = 'confirm-password', label = 'New password', confirmationLabel = 'Confirm new password',
  passwordError = '', confirmationError = '', passwordPlaceholder = 'Enter your password',
  confirmationPlaceholder = 'Re-enter your password' }) {
  const [shown, setShown] = useState(false);
  const [confirmShown, setConfirmShown] = useState(false);
  const [capsLock, setCapsLock] = useState(false);
  const checkCapsLock = event => setCapsLock(Boolean(event.getModifierState?.('CapsLock')));
  const feedback = passwordFeedback(password, confirmation);
  const immediateIssue = ['CONTROL', 'TOO_LONG'].includes(feedback.issue)
    || (feedback.issue === 'BLANK' && feedback.length >= 8);
  const showFieldError = Boolean(passwordError) || (!feedback.lengthValid && (immediateIssue || (touched && Boolean(password))));
  const guidanceId = `${passwordId}-requirements`;
  const passwordAction = label === 'Password' ? 'password' : 'new password';
  return <>
    <AuthInput id={passwordId} name="password" type={shown ? 'text' : 'password'} label={label} autoComplete="new-password" placeholder={passwordPlaceholder}
      onKeyDown={checkCapsLock} onKeyUp={checkCapsLock} autoCapitalize="none" spellCheck={false}
      aria-describedby={`${guidanceId}${showFieldError ? ` ${passwordId}-error` : ''}`} value={password} onChange={e => onPassword(e.target.value)}
      onBlur={event => { setCapsLock(false); onBlur?.(event); }} inputRef={inputRef} required disabled={disabled}
      error={passwordError || (showFieldError ? feedback.errorMessage : '')}
      suffix={<button type="button" className="zp-password-toggle" aria-label={`${shown ? 'Hide' : 'Show'} ${passwordAction}`} aria-pressed={shown} onClick={() => setShown(v => !v)} disabled={disabled}>{shown ? <EyeOff size={19}/> : <Eye size={19}/>}</button>}/>
    {!showFieldError && <div className="zp-password-guidance">
      <p id={guidanceId} role="status">
        {feedback.guidanceText}
      </p>
      {capsLock && <p role="status">Caps Lock is on.</p>}
    </div>}
    {showFieldError && capsLock && <div className="zp-password-guidance"><p role="status">Caps Lock is on.</p></div>}
    <AuthInput id={confirmationId} name="confirmPassword" type={confirmShown ? 'text' : 'password'} label={confirmationLabel} autoComplete="new-password" placeholder={confirmationPlaceholder} autoCapitalize="none" spellCheck={false}
      onKeyDown={checkCapsLock} onKeyUp={checkCapsLock} onBlur={() => setCapsLock(false)}
      value={confirmation} onChange={e => onConfirmation(e.target.value)} required disabled={disabled}
      error={confirmationError || (feedback.mismatch ? "Passwords don't match." : '')} valid={feedback.matches}
      suffix={<button type="button" className="zp-password-toggle" aria-label={confirmShown ? 'Hide confirmation password' : 'Show confirmation password'} aria-pressed={confirmShown} onClick={() => setConfirmShown(v => !v)} disabled={disabled}>{confirmShown ? <EyeOff size={19}/> : <Eye size={19}/>}</button>}/>
    {feedback.matches && <p className="zp-password-match" role="status">Passwords match.</p>}
  </>;
}
