const configuredPasswordLogin = import.meta.env?.VITE_ENABLE_PASSWORD_LOGIN;
export const passwordLoginEnabled = configuredPasswordLogin === 'true'
  || (import.meta.env?.DEV === true && configuredPasswordLogin !== 'false');
