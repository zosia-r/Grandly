import React, { useCallback, useEffect, useMemo, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import { ApiError } from "../api/client";
import { getCaregiver, registerCaregiver } from "../api/caregivers";
import type { Caregiver } from "../api/caregivers";
import { auth, logout } from "../firebase";
import { AuthContext } from "./AuthContext";
import type { AuthContextValue, AuthState } from "./AuthContext";
import { isSessionIdle, readCaregiverId, storeCaregiverId } from "./session";
import { useIdleLogout } from "./useIdleLogout";

// If Firebase fails to restore the session (e.g. broken IndexedDB), its listener never fires;
// after this time the app stops waiting and shows the login screen
const AUTH_INIT_TIMEOUT_MS = 10 * 1000;

const DEFAULT_SYNC_ERROR = "Nie udało się zalogować. Spróbuj ponownie.";

const SYNC_ERROR_MESSAGES: Record<number, string> = {
  403: "To konto Google nie ma zweryfikowanego adresu e-mail.",
  409: "Ten adres e-mail jest już przypisany do innego konta. Skontaktuj się z administratorem.",
  503: "Usługa logowania jest chwilowo niedostępna. Spróbuj ponownie później.",
};

const getSyncErrorMessage = (err: unknown): string => {
  if (err instanceof ApiError) {
    return SYNC_ERROR_MESSAGES[err.status] ?? DEFAULT_SYNC_ERROR;
  }
  // fetch rejects with a TypeError when the backend cannot be reached at all
  if (err instanceof TypeError) {
    return "Nie udało się połączyć z serwerem. Spróbuj ponownie później.";
  }
  return DEFAULT_SYNC_ERROR;
};

// After a login the user is registered first (POST) and the data is read by id (GET);
// after a page refresh the remembered id is enough
const loadCaregiver = async (uid: string): Promise<Caregiver> => {
  const storedId = readCaregiverId(uid);
  if (storedId) {
    try {
      return await getCaregiver(storedId);
    } catch (err) {
      // The remembered record is gone or not this user's (both are 404): register again below
      if (!(err instanceof ApiError && err.status === 404)) throw err;
    }
  }

  const { id } = await registerCaregiver();
  storeCaregiverId(uid, id);
  return getCaregiver(id);
};

// Keeps the Firebase session in React state; Firebase itself persists it in IndexedDB.
// A user counts as logged in only after the backend has verified the token and returned
// their caregiver record (created on the first login).
export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [state, setState] = useState<AuthState>({ user: null, caregiver: null, loading: true, error: null });

  useEffect(() => {
    const initTimeout = window.setTimeout(() => {
      setState((prev) => (prev.loading ? { ...prev, user: null, caregiver: null, loading: false } : prev));
    }, AUTH_INIT_TIMEOUT_MS);

    const unsubscribe = onAuthStateChanged(auth, async (user) => {
      window.clearTimeout(initTimeout);

      if (!user) {
        // Keeps the error of a rejected login, so the login screen can show it
        setState((prev) => ({ user: null, caregiver: null, loading: false, error: prev.error }));
        return;
      }

      // A session restored after the browser was closed longer than the idle timeout is ended
      if (isSessionIdle()) {
        logout().catch(() => setState((prev) => ({ ...prev, user: null, caregiver: null, loading: false })));
        return;
      }

      setState((prev) => ({ ...prev, loading: true, error: null }));

      try {
        const caregiver = await loadCaregiver(user.uid);
        // Another user signed in (or this one signed out) while the request was running
        if (auth.currentUser?.uid !== user.uid) return;
        setState({ user, caregiver, loading: false, error: null });
      } catch (err) {
        if (auth.currentUser && auth.currentUser.uid !== user.uid) return;
        console.error("Backend rejected the login:", err);
        setState({ user: null, caregiver: null, loading: false, error: getSyncErrorMessage(err) });
        // Without a caregiver record the app cannot work, so the Firebase session is ended too
        logout().catch(() => undefined);
      }
    });

    return () => {
      window.clearTimeout(initTimeout);
      unsubscribe();
    };
  }, []);

  useIdleLogout(state.user !== null);

  const clearError = useCallback(() => setState((prev) => ({ ...prev, error: null })), []);
  const value = useMemo<AuthContextValue>(() => ({ ...state, clearError }), [state, clearError]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
