import { initializeApp } from "firebase/app";
import type { FirebaseApp, FirebaseOptions } from "firebase/app";
import {
  getAuth,
  getRedirectResult,
  GoogleAuthProvider,
  reauthenticateWithPopup,
  signOut,
  signInWithPopup,
  signInWithRedirect,
} from "firebase/auth";
import type { Auth } from "firebase/auth";
import { clearActivity, clearCaregiverId, markActivity } from "./auth/session";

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

// The backend allows irreversible actions (e.g. deleting a senior) only within 5 minutes of signing in;
// a minute less leaves time for the request itself
const RECENT_SIGN_IN_MS = 4 * 60 * 1000;

// Asks the caregiver to sign in again with Google when their sign-in is too old for an irreversible action.
// Popup only: a redirect would leave the page and lose the open dialog
export const ensureRecentSignIn = async (): Promise<void> => {
  const user = auth.currentUser;
  if (!user) throw new Error("Not signed in");

  const { authTime } = await user.getIdTokenResult();
  if (Date.now() - new Date(authTime).getTime() < RECENT_SIGN_IN_MS) return;

  await reauthenticateWithPopup(user, googleProvider);
  markActivity();
  // The next request then carries the new auth_time
  await user.getIdToken(true);
};

export const logout = async (): Promise<void> => {
  await signOut(auth);
  clearActivity();
  clearCaregiverId();
};
