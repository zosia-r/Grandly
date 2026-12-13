import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { onAuthStateChanged } from "firebase/auth";
import type { User } from "firebase/auth";
import { ApiError } from "../api/client";
import { deleteCaregiver, getCaregiver, registerCaregiver, updateCaregiver as updateCaregiverRequest } from "../api/caregivers";
import type { Caregiver, CaregiverFormData } from "../api/caregivers";
import { auth, ensureRecentSignIn, logout, usesPasswordSignIn } from "../firebase";
import { queryClient } from "../api/query-client";
import { deletePhoto, uploadPhoto } from "../api/photos";
import { PhotoSaveError } from "../features/photos/photo-file";
import { KEEP_PHOTO, type PhotoChange } from "../features/photos/photo-draft";
import { AuthContext } from "./auth-context";
import type { AuthContextValue, AuthState } from "./auth-context";
import { isSessionIdle, readCaregiverId, storeCaregiverId } from "./session";
import { useIdleLogout } from "./useIdleLogout";
import { i18n } from "../i18n";

// If Firebase fails to restore the session (e.g. broken IndexedDB), its listener never fires;
// after this time the app stops waiting and shows the login screen
const AUTH_INIT_TIMEOUT_MS = 10 * 1000;

// Backend statuses with their own message in login:syncErrors
const SYNC_ERROR_KEYS = {
  403: "unverifiedEmail",
  409: "emailTaken",
  503: "unavailable",
} as const;

const isSyncErrorStatus = (status: number): status is keyof typeof SYNC_ERROR_KEYS => status in SYNC_ERROR_KEYS;

const getSyncErrorMessage = (err: unknown): string => {
  if (err instanceof ApiError) {
    return i18n.t(`login:syncErrors.${isSyncErrorStatus(err.status) ? SYNC_ERROR_KEYS[err.status] : "default"}`);
  }
  // fetch rejects with a TypeError when the backend cannot be reached at all
  if (err instanceof TypeError) {
    return i18n.t("errors:network");
  }
  return i18n.t("login:syncErrors.default");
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

// The backend refuses an unverified email, so such a password account waits on the login screen
const needsEmailVerification = (user: User): boolean => !user.emailVerified && usesPasswordSignIn(user);

const SIGNED_OUT: AuthState = { user: null, caregiver: null, loading: false, error: null, unverifiedUser: null };

// Keeps the Firebase session in React state; Firebase itself persists it in IndexedDB.
// A user counts as logged in only after the backend has verified the token and returned
// their caregiver record (created on the first login).
export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [state, setState] = useState<AuthState>({ ...SIGNED_OUT, loading: true });
  // The user whose caregiver record is loaded; Firebase may report the same user again
  // (e.g. after re-authentication), which must not reload the whole app
  const loadedUid = useRef<string | null>(null);

  // Lets the backend verify the user and loads their caregiver record
  const signInToBackend = useCallback(async (user: User) => {
    // The user signed out (e.g. "use a different account") while the caller was waiting
    if (auth.currentUser?.uid !== user.uid) return;
    setState((prev) => ({ ...prev, loading: true, error: null, unverifiedUser: null }));

    try {
      const caregiver = await loadCaregiver(user.uid);
      // Another user signed in (or this one signed out) while the request was running
      if (auth.currentUser?.uid !== user.uid) return;
      loadedUid.current = user.uid;
      setState({ user, caregiver, loading: false, error: null, unverifiedUser: null });
    } catch (err) {
      if (auth.currentUser && auth.currentUser.uid !== user.uid) return;
      console.error("Backend rejected the login:", err);
      setState({ ...SIGNED_OUT, error: getSyncErrorMessage(err) });
      // Without a caregiver record the app cannot work, so the Firebase session is ended too
      logout().catch(() => undefined);
    }
  }, []);

  useEffect(() => {
    const initTimeout = window.setTimeout(() => {
      setState((prev) => (prev.loading ? { ...prev, user: null, caregiver: null, loading: false } : prev));
    }, AUTH_INIT_TIMEOUT_MS);

    const unsubscribe = onAuthStateChanged(auth, async (user) => {
      window.clearTimeout(initTimeout);

      if (user && user.uid === loadedUid.current) {
        setState((prev) => ({ ...prev, user }));
        return;
      }

      // Another user or none: nothing cached for the previous one may be shown
      loadedUid.current = null;
      queryClient.clear();

      if (!user) {
        // Keeps the error of a rejected login, so the login screen can show it
        setState((prev) => ({ ...SIGNED_OUT, error: prev.error }));
        return;
      }

      // A session restored after the browser was closed longer than the idle timeout is ended
      if (isSessionIdle()) {
        logout().catch(() => setState((prev) => ({ ...prev, user: null, caregiver: null, loading: false })));
        return;
      }

      if (needsEmailVerification(user)) {
        setState({ ...SIGNED_OUT, unverifiedUser: user });
        return;
      }

      await signInToBackend(user);
    });

    return () => {
      window.clearTimeout(initTimeout);
      unsubscribe();
    };
  }, [signInToBackend]);

  useIdleLogout(state.user !== null);

  const clearError = useCallback(() => setState((prev) => ({ ...prev, error: null })), []);

  // Firebase does not report a verified email by itself (the link is opened on Firebase's page),
  // the user has to be reloaded
  const checkEmailVerified = useCallback(async () => {
    const user = auth.currentUser;
    if (!user || !needsEmailVerification(user)) return false;

    await user.reload();
    if (!user.emailVerified) return false;

    // The cached ID token still says email_verified: false
    await user.getIdToken(true);
    await signInToBackend(user);
    return true;
  }, [signInToBackend]);

  const caregiverId = state.caregiver?.id;

  const updateCaregiver = useCallback(
    async (data: CaregiverFormData, photo: PhotoChange = KEEP_PHOTO) => {
      if (!caregiverId) return;
      const caregiver = await updateCaregiverRequest(caregiverId, data);
      setState((prev) => ({ ...prev, caregiver }));
      if (photo.type === "keep") return;

      try {
        if (photo.type === "set") {
          const withPhoto = await uploadPhoto<Caregiver>("caregivers", caregiverId, photo.file);
          setState((prev) => ({ ...prev, caregiver: withPhoto }));
        } else {
          await deletePhoto("caregivers", caregiverId);
          setState((prev) => ({ ...prev, caregiver: prev.caregiver && { ...prev.caregiver, photo_updated_at: null } }));
        }
      } catch (err) {
        throw new PhotoSaveError(err);
      }
    },
    [caregiverId],
  );

  // An account already deleted elsewhere (404) counts as deleted too
  const deleteAccount = useCallback(
    async (password?: string) => {
      if (!caregiverId) return;
      await ensureRecentSignIn(password);
      try {
        await deleteCaregiver(caregiverId);
      } catch (err) {
        if (!(err instanceof ApiError && err.status === 404)) throw err;
      }
      await logout();
    },
    [caregiverId],
  );

  const value = useMemo<AuthContextValue>(
    () => ({ ...state, clearError, checkEmailVerified, updateCaregiver, deleteAccount }),
    [state, clearError, checkEmailVerified, updateCaregiver, deleteAccount],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
