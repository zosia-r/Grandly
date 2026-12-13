import { i18n } from "../../i18n";
import { ApiError, RECENT_LOGIN_REQUIRED } from "../../api/client";
import { describeApiError } from "../../api/errors";

// The user closing the popup is not an error worth showing
const IGNORED_AUTH_ERRORS = ["auth/popup-closed-by-user", "auth/cancelled-popup-request"];

// Errors where "try again" is not enough – the user needs to know what to do (login:authErrors)
const AUTH_ERROR_KEYS = {
  "auth/popup-blocked": "popupBlocked",
  "auth/network-request-failed": "networkRequestFailed",
  "auth/too-many-requests": "tooManyRequests",
  "auth/user-disabled": "userDisabled",
  "auth/unauthorized-domain": "unauthorizedDomain",
  // The link in a verification or reset email leads to a domain missing from Authorized domains
  "auth/unauthorized-continue-uri": "unauthorizedDomain",
  "auth/invalid-continue-uri": "unauthorizedDomain",
  "auth/account-exists-with-different-credential": "accountExistsWithDifferentCredential",
  // With email enumeration protection Firebase reports a wrong password and an unknown email alike;
  // the other two codes come from projects without it
  "auth/invalid-credential": "invalidCredential",
  "auth/wrong-password": "invalidCredential",
  "auth/user-not-found": "invalidCredential",
  "auth/email-already-in-use": "emailAlreadyInUse",
  "auth/weak-password": "weakPassword",
  "auth/password-does-not-meet-requirements": "weakPassword",
  "auth/invalid-email": "invalidEmail",
  // Email/Password is not enabled in the Firebase console
  "auth/operation-not-allowed": "operationNotAllowed",
} as const;

// Own keys only: `in` would also accept inherited ones such as "toString"
const isKnownAuthError = (code: string): code is keyof typeof AUTH_ERROR_KEYS => Object.hasOwn(AUTH_ERROR_KEYS, code);

// The `code` of a FirebaseError; anything can be thrown, so nothing is assumed about `err`
export const authErrorCode = (err: unknown): string | undefined => {
  if (typeof err !== "object" || err === null || !("code" in err)) return undefined;
  return typeof err.code === "string" ? err.code : undefined;
};

// Returns null for errors that should not be shown
export const getAuthErrorMessage = (err: unknown): string | null => {
  const code = authErrorCode(err);
  if (code && IGNORED_AUTH_ERRORS.includes(code)) return null;
  return i18n.t(`login:authErrors.${code && isKnownAuthError(code) ? AUTH_ERROR_KEYS[code] : "default"}`);
};

const REAUTH_CANCELLED_ERRORS = ["auth/popup-closed-by-user", "auth/cancelled-popup-request", "auth/user-cancelled"];
const POPUP_BLOCKED_ERROR = "auth/popup-blocked";
const WRONG_PASSWORD_ERRORS = ["auth/invalid-credential", "auth/wrong-password", "auth/missing-password"];
const TOO_MANY_REQUESTS_ERROR = "auth/too-many-requests";

// Message for a failed irreversible delete, which signs the user in again first (DeleteConfirmDialog)
export const describeDeleteError = (err: unknown, reauthMessage: string, errorFallback: string): string => {
  const code = authErrorCode(err);
  const needsSignIn = err instanceof ApiError && err.detail === RECENT_LOGIN_REQUIRED;
  if (needsSignIn || (code && REAUTH_CANCELLED_ERRORS.includes(code))) return reauthMessage;
  if (code === POPUP_BLOCKED_ERROR) return i18n.t("errors:popupBlocked");
  if (code && WRONG_PASSWORD_ERRORS.includes(code)) return i18n.t("errors:wrongPassword");
  if (code === TOO_MANY_REQUESTS_ERROR) return i18n.t("errors:tooManyAttempts");
  return describeApiError(err, errorFallback);
};
