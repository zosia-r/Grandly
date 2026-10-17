import React, { useEffect, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import { auth, logout } from "../firebase";
import { AuthContext } from "./AuthContext";
import type { AuthState } from "./AuthContext";
import { isSessionIdle } from "./session";
import { useIdleLogout } from "./useIdleLogout";

// If Firebase fails to restore the session (e.g. broken IndexedDB), its listener never fires;
// after this time the app stops waiting and shows the login screen
const AUTH_INIT_TIMEOUT_MS = 10 * 1000;

// Keeps the Firebase session in React state; Firebase itself persists it in IndexedDB
export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [state, setState] = useState<AuthState>({ user: null, loading: true });

  useEffect(() => {
    const initTimeout = window.setTimeout(() => {
      setState((prev) => (prev.loading ? { user: null, loading: false } : prev));
    }, AUTH_INIT_TIMEOUT_MS);

    const unsubscribe = onAuthStateChanged(auth, (user) => {
      window.clearTimeout(initTimeout);
      // A session restored after the browser was closed longer than the idle timeout is ended
      if (user && isSessionIdle()) {
        logout().catch(() => setState({ user: null, loading: false }));
        return;
      }
      setState({ user, loading: false });
    });

    return () => {
      window.clearTimeout(initTimeout);
      unsubscribe();
    };
  }, []);

  useIdleLogout(state.user !== null);

  return <AuthContext.Provider value={state}>{children}</AuthContext.Provider>;
};
