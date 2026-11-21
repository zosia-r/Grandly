import { createContext, useContext } from "react";
import type { User } from "firebase/auth";
import type { Caregiver, CaregiverFormData } from "../api/caregivers";

export interface AuthState {
  // Set only once the backend has accepted the user, together with their caregiver record
  user: User | null;
  caregiver: Caregiver | null;
  // True until Firebase restores (or rules out) a persisted session and the backend confirms it
  loading: boolean;
  // Why the last login was rejected, shown on the login screen
  error: string | null;
}

export interface AuthContextValue extends AuthState {
  clearError: () => void;
  updateCaregiver: (data: CaregiverFormData) => Promise<void>;
  // May open a Google sign-in popup first; signs out once the account is gone
  deleteAccount: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export const useAuth = (): AuthContextValue => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return context;
};
