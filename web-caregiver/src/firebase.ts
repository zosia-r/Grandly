import { initializeApp } from "@firebase/app";
import type { FirebaseApp } from "@firebase/app";
import { getAnalytics, isSupported } from "@firebase/analytics";
import type { Analytics } from "@firebase/analytics";
import {
  getAuth,
  GoogleAuthProvider,
  signOut,
  signInWithPopup,
} from "@firebase/auth";
import type { UserCredential, Auth } from "@firebase/auth";

interface FirebaseAuthConfig {
  apiKey?: string;
  authDomain?: string;
  projectId?: string;
  storageBucket?: string;
  messagingSenderId?: string;
  appId?: string;
  measurementId?: string;
}

const firebaseConfig: FirebaseAuthConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  storageBucket: import.meta.env.VITE_FIREBASE_STORAGE_BUCKET,
  messagingSenderId: import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
  measurementId: import.meta.env.VITE_FIREBASE_MEASUREMENT_ID,
};

const app: FirebaseApp = initializeApp(firebaseConfig);

export let analytics: Analytics | null = null;

if (typeof window !== "undefined") {
  void isSupported()
    .then((supported) => {
      if (supported) {
        analytics = getAnalytics(app);
      }
    })
    .catch(() => {
      analytics = null;
    });
}

export const auth: Auth = getAuth(app);
export const googleProvider: GoogleAuthProvider = new GoogleAuthProvider();

export interface LoginResult {
  user: UserCredential["user"];
  idToken: string;
}

export const loginWithGoogle = async (): Promise<LoginResult> => {
  try {
    const result: UserCredential = await signInWithPopup(auth, googleProvider);
    const idToken: string = await result.user.getIdToken();
    return { user: result.user, idToken };
  } catch (error) {
    console.error("Error during Google SSO login:", error);
    throw error;
  }
};

export const logout = async (): Promise<void> => {
  await signOut(auth);
};