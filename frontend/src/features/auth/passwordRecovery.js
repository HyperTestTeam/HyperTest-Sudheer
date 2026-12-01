import { passwordLoginEnabled } from './passwordLogin';
import { passwordCreationEnabled } from './passwordCreation';
export const passwordRecoveryEnabled = passwordLoginEnabled && passwordCreationEnabled
  && (import.meta.env?.VITE_ENABLE_PASSWORD_RECOVERY === 'true'
    || (import.meta.env?.DEV === true && import.meta.env?.VITE_ENABLE_PASSWORD_RECOVERY !== 'false'));
