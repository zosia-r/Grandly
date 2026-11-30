import { createContext, useContext } from "react";
import type { User } from "firebase/auth";
import type { Caregiver, CaregiverFormData } from "../api/caregivers";
import type { PhotoChange } from "../features/photos/photo-draft";

export interface AuthState {
  // Set only once the backend has accepted the user, together with their caregiver record
  user: User | null;
  caregiver: Caregiver | null;
  // True until Firebase restores (or rules out) a persisted session and the backend confirms it
  loading: boolean;
  // Why the last login was rejected, shown on the login screen
  error: string | null;
  // Signed in to Firebase with an email and password whose address is not verified yet;
  // the backend would refuse it, so the login screen asks to click the link in the email
  unverifiedUser: User | null;
}

export interface AuthContextValue extends AuthState {
  clearError: () => void;
  // Re-reads the unverified user from Firebase and signs in once the email is verified;
  // false while it still is not
  checkEmailVerified: () => Promise<boolean>;
  updateCaregiver: (data: CaregiverFormData, photo?: PhotoChange) => Promise<void>;
  // May open a Google sign-in popup first (a password account passes its password instead);
  // signs out once the account is gone
  deleteAccount: (password?: string) => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export const useAuth = (): AuthContextValue => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return context;
};
