import { initializeApp } from "firebase/app";
import type { FirebaseApp, FirebaseOptions } from "firebase/app";
import {
  getAuth,
  getRedirectResult,
  GoogleAuthProvider,
  signOut,
  signInWithPopup,
  signInWithRedirect,
} from "firebase/auth";
import type { UserCredential, Auth } from "firebase/auth";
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

export interface LoginResult {
  user: UserCredential["user"];
  idToken: string;
}

export const loginWithGoogle = async (): Promise<LoginResult> => {
  // Starts the inactivity clock fresh, so an old timestamp does not end the new session
  markActivity();
  try {
    const result: UserCredential = await signInWithPopup(auth, googleProvider);
    const idToken: string = await result.user.getIdToken();
    return { user: result.user, idToken };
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

export const logout = async (): Promise<void> => {
  await signOut(auth);
  clearActivity();
  clearCaregiverId();
};
