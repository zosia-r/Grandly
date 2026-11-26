import { initializeApp } from "firebase/app";
import type { FirebaseApp, FirebaseOptions } from "firebase/app";
import {
  createUserWithEmailAndPassword,
  EmailAuthProvider,
  getAuth,
  getRedirectResult,
  GoogleAuthProvider,
  reauthenticateWithCredential,
  reauthenticateWithPopup,
  sendEmailVerification,
  sendPasswordResetEmail,
  signOut,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  updateProfile,
} from "firebase/auth";
import type { ActionCodeSettings, Auth, User } from "firebase/auth";
import { clearActivity, clearCaregiverId, markActivity } from "./auth/session";
import { isPasswordOnlyAccount } from "./auth/sign-in-method";
import { ROUTES } from "./routes";

const REQUIRED_ENV_VARS = [
  "VITE_FIREBASE_API_KEY",
  "VITE_FIREBASE_AUTH_DOMAIN",
  "VITE_FIREBASE_PROJECT_ID",
  "VITE_FIREBASE_APP_ID",
] as const;

// Fail fast with a clear message instead of a cryptic auth/invalid-api-key on the first login
const missingEnvVars = REQUIRED_ENV_VARS.filter((name) => !import.meta.env[name]);
if (missingEnvVars.length > 0) {
  throw new Error(`Missing Firebase configuration: ${missingEnvVars.join(", ")}. Set them in web-caregiver/.env.`);
}

const firebaseConfig: FirebaseOptions = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
};

const app: FirebaseApp = initializeApp(firebaseConfig);

export const auth: Auth = getAuth(app);
export const googleProvider: GoogleAuthProvider = new GoogleAuthProvider();
// Always show the account chooser, so switching users on a shared computer is possible
googleProvider.setCustomParameters({ prompt: "select_account" });

// Errors after which the popup flow cannot work in this browser, so a full-page redirect is used instead
const POPUP_UNAVAILABLE_ERRORS = ["auth/popup-blocked", "auth/operation-not-supported-in-this-environment"];

// The signed-in user is picked up by onAuthStateChanged in AuthProvider
export const loginWithGoogle = async (): Promise<void> => {
  // Starts the inactivity clock fresh, so an old timestamp does not end the new session
  markActivity();
  try {
    await signInWithPopup(auth, googleProvider);
  } catch (error) {
    const code = (error as { code?: string }).code;
    if (code && POPUP_UNAVAILABLE_ERRORS.includes(code)) {
      // Navigates away; the result is picked up by onAuthStateChanged after returning
      return signInWithRedirect(auth, googleProvider);
    }
    console.error("Error during Google SSO login:", error);
    throw error;
  }
};

// Surfaces an error of a redirect login (the popup fallback) once the user is back on the page
export const completeRedirectLogin = async (): Promise<void> => {
  await getRedirectResult(auth);
};

// Links in Firebase emails (verification, password reset) lead back to the login screen.
// The domain must be in Firebase's Authorized domains, otherwise sending fails with auth/unauthorized-continue-uri
const emailActionSettings = (): ActionCodeSettings => ({ url: `${window.location.origin}${ROUTES.login}` });

export const loginWithEmail = async (email: string, password: string): Promise<void> => {
  markActivity();
  await signInWithEmailAndPassword(auth, email.trim(), password);
};

// Firebase limits verification emails itself; this only keeps the resend button from being hammered.
// Kept in memory: after a page refresh the button is available again
export const VERIFICATION_EMAIL_COOLDOWN_MS = 60 * 1000;
let lastVerificationEmailAt = 0;

export const verificationEmailCooldownLeft = (now: number = Date.now()): number =>
  Math.max(0, lastVerificationEmailAt + VERIFICATION_EMAIL_COOLDOWN_MS - now);

export const sendVerificationEmail = async (user: User): Promise<void> => {
  await sendEmailVerification(user, emailActionSettings());
  lastVerificationEmailAt = Date.now();
};

// The display name is set before the backend sees the user: it reads first and last name from it.
// The backend accepts the account only once the email is verified, see AuthProvider.
// If a step after creating the account fails, the account stays and the error is thrown: the login
// screen then shows the verification view (the user is signed in) with the error above it
export const registerWithEmail = async (
  email: string,
  password: string,
  firstName: string,
  lastName: string,
): Promise<void> => {
  markActivity();
  const { user } = await createUserWithEmailAndPassword(auth, email.trim(), password);
  await updateProfile(user, { displayName: `${firstName} ${lastName}` });
  await sendVerificationEmail(user);
};

// With email enumeration protection on, Firebase does not reveal whether the address has an account
export const resetPassword = async (email: string): Promise<void> => {
  await sendPasswordResetEmail(auth, email.trim(), emailActionSettings());
};

// A password-only account re-authenticates with the password, not a popup
export const usesPasswordSignIn = (user: User | null = auth.currentUser): boolean =>
  isPasswordOnlyAccount(user?.providerData.map((info) => info.providerId) ?? []);

// The backend allows irreversible actions (e.g. deleting a senior) only within 5 minutes of signing in;
// a minute less leaves time for the request itself
const RECENT_SIGN_IN_MS = 4 * 60 * 1000;

// Asks the caregiver to sign in again when their sign-in is too old for an irreversible action.
// A password account always confirms with the password typed in the dialog (the wrong one is
// rejected right away); a Google account uses a popup only when needed – a redirect would leave
// the page and lose the open dialog
export const ensureRecentSignIn = async (password?: string): Promise<void> => {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in");

  if (usesPasswordSignIn(user)) {
    // Same code as Firebase's own, so the dialog shows the same message
    if (!user.email || !password) throw Object.assign(new Error("Password required"), { code: "auth/missing-password" });
    await reauthenticateWithCredential(user, EmailAuthProvider.credential(user.email, password));
  } else {
    const { authTime } = await user.getIdTokenResult();
    if (Date.now() - new Date(authTime).getTime() < RECENT_SIGN_IN_MS) return;
    await reauthenticateWithPopup(user, googleProvider);
  }

  markActivity();
  // The next request then carries the new auth_time
  await user.getIdToken(true);
};

export const logout = async (): Promise<void> => {
  await signOut(auth);
  clearActivity();
  clearCaregiverId();
};
