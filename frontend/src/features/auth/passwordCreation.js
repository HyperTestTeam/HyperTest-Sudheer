const configuredPasswordCreation = import.meta.env?.VITE_ENABLE_PASSWORD_CREATION;
export const passwordCreationEnabled = configuredPasswordCreation === 'true'
  || (import.meta.env?.DEV === true && configuredPasswordCreation !== 'false');

const configuredMinimum = import.meta.env?.VITE_PASSWORD_MIN_LENGTH;
const parsedMinimum = configuredMinimum === undefined || configuredMinimum === ''
  ? 8
  : Number(configuredMinimum);
if (!Number.isInteger(parsedMinimum) || parsedMinimum < 8 || parsedMinimum > 128) {
  throw new Error('VITE_PASSWORD_MIN_LENGTH must be an integer from 8 to 128.');
}

export const PASSWORD_MIN_LENGTH = parsedMinimum;
export const PASSWORD_MAX_LENGTH = 128;

function hasInvalidCodeUnits(raw) {
  if (typeof raw !== 'string' || raw.length > 1024) return true;
  for (let i = 0; i < raw.length; i += 1) {
    const code = raw.charCodeAt(i);
    if (code >= 0xd800 && code <= 0xdbff) {
      const next = raw.charCodeAt(i + 1);
      if (!(next >= 0xdc00 && next <= 0xdfff)) return true;
      i += 1;
    } else if (code >= 0xdc00 && code <= 0xdfff) {
      return true;
    }
  }
  return false;
}

export function passwordFeedback(password = '', confirmation = '') {
  const safePassword = typeof password === 'string' ? password : '';
  const safeConfirmation = typeof confirmation === 'string' ? confirmation : '';
  const badSurrogate = hasInvalidCodeUnits(safePassword);
  const normalized = badSurrogate ? '' : safePassword.normalize('NFC');
  const length = badSurrogate ? Array.from(safePassword).length : Array.from(normalized).length;
  const hasControl = badSurrogate || Array.from(normalized).some((character) => {
    const code = character.codePointAt(0);
    return code < 32 || (code >= 127 && code <= 159) || (code >= 0xd800 && code <= 0xdfff);
  });
  const isEmpty = normalized.length === 0 && !badSurrogate;
  const isBlank = !badSurrogate && !isEmpty && Array.from(normalized).every((character) => {
    const code = character.codePointAt(0);
    return (code >= 9 && code <= 13) || code === 32 || code === 0x85 || code === 0xa0
      || code === 0x1680 || (code >= 0x2000 && code <= 0x200a) || code === 0x2028
      || code === 0x2029 || code === 0x202f || code === 0x205f || code === 0x3000
      || code === 0xfeff;
  });
  const tooShort = !badSurrogate && !isEmpty && !isBlank && length < PASSWORD_MIN_LENGTH;
  const tooLong = !badSurrogate && length > PASSWORD_MAX_LENGTH;
  let issue = null;
  let errorMessage = '';
  let guidanceText = `Use at least ${PASSWORD_MIN_LENGTH} characters. Longer, unique passphrases are recommended.`;

  if (hasControl) {
    issue = 'CONTROL';
    errorMessage = 'Control characters are not supported.';
    guidanceText = errorMessage;
  } else if (isBlank) {
    issue = 'BLANK';
    errorMessage = 'Password cannot be only spaces.';
    guidanceText = errorMessage;
  } else if (tooLong) {
    issue = 'TOO_LONG';
    errorMessage = `Use at most ${PASSWORD_MAX_LENGTH} characters.`;
    guidanceText = errorMessage;
  } else if (isEmpty) {
    issue = 'EMPTY';
    errorMessage = `Use ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} characters.`;
  } else if (tooShort) {
    issue = 'TOO_SHORT';
    errorMessage = `Use ${PASSWORD_MIN_LENGTH}–${PASSWORD_MAX_LENGTH} characters.`;
    guidanceText = `Use at least ${PASSWORD_MIN_LENGTH} characters (${length}/${PASSWORD_MIN_LENGTH}).`;
  } else {
    guidanceText = 'Meets the basic length requirement. A longer, unique passphrase is recommended.';
  }

  const lengthValid = issue === null;
  const hasConfirmation = safeConfirmation.length > 0;
  const matches = hasConfirmation && !badSurrogate && safeConfirmation.normalize('NFC') === normalized;
  const mismatch = hasConfirmation && !matches;

  return {
    length,
    lengthValid,
    valid: lengthValid,
    issue,
    errorMessage,
    guidanceText,
    matches,
    mismatch,
  };
}
