// Firebase provider ids, as in EmailAuthProvider.PROVIDER_ID and GoogleAuthProvider.PROVIDER_ID;
// kept as plain strings so this file has no Firebase import and can be unit tested
export const PASSWORD_PROVIDER_ID = "password";
export const GOOGLE_PROVIDER_ID = "google.com";

// An account that can sign in only with its password. One with Google linked as well signs in again
// with Google (a popup), which also works when the user does not remember the password
export const isPasswordOnlyAccount = (providerIds: readonly string[]): boolean =>
  providerIds.includes(PASSWORD_PROVIDER_ID) && !providerIds.includes(GOOGLE_PROVIDER_ID);
