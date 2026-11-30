import { maskEmail, maskMobile } from '../../Pages/Register/registrationState';
import './VerifiedContactGuidance.css';

export default function VerifiedContactGuidance({
  identifier,
  disabled = false,
  showMaskedIdentifier = false,
  showAlternative = true,
  onChangeIdentifier,
  onContinueAlternative,
}) {
  const value = typeof identifier === 'string' ? identifier.trim() : '';
  if (!value) return null;

  const channel = value.includes('@') ? 'email' : 'mobile';
  const alternative = channel === 'email' ? 'mobile' : 'email';
  const maskedIdentifier = channel === 'email' ? maskEmail(value) : maskMobile(value);

  return (
    <section className="zp-contact-guidance" aria-label="Other sign-in options">
      {showMaskedIdentifier && (
        <p className="zp-contact-guidance-destination">
          Code request for <strong>{maskedIdentifier}</strong>
        </p>
      )}
      <p>
        {channel === 'email'
          ? "If your email isn't verified, try signing in with your verified mobile number."
          : "If your mobile number isn't verified, try signing in with your verified email address."}
      </p>
      <div className="zp-contact-guidance-actions">
        {onChangeIdentifier && (
          <button type="button" disabled={disabled} onClick={onChangeIdentifier}>
            Change {channel === 'email' ? 'email address' : 'mobile number'}
          </button>
        )}
        {showAlternative && onContinueAlternative && (
          <button
            type="button"
            disabled={disabled}
            onClick={() => onContinueAlternative(alternative)}
          >
            Continue with {alternative}
          </button>
        )}
      </div>
    </section>
  );
}
