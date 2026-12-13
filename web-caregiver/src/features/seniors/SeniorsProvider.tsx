import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError } from '../../api/client';
import {
  createSenior,
  deleteSenior as deleteSeniorRequest,
  listSeniors,
  toSenior,
  updateSenior as updateSeniorRequest,
  type SeniorResponse,
} from '../../api/seniors';
import { deletePhoto, uploadPhoto } from '../../api/photos';
import { PhotoSaveError } from '../photos/photo-file';
import type { PhotoChange } from '../photos/photo-draft';
import { ensureRecentSignIn } from '../../firebase';
import { SeniorsContext } from './seniors-context';
import { nextSeniorId, type Senior, type SeniorFormData } from './seniors-data';

const SELECTED_SENIOR_KEY = 'grandly:selectedSeniorId';

// Ids are UUIDs, so an id stored by another caregiver in this browser never matches
// their list and the first senior is selected instead
const readSelectedId = (): string | null => {
  try {
    return localStorage.getItem(SELECTED_SENIOR_KEY);
  } catch {
    return null;
  }
};

const storeSelectedId = (id: string): void => {
  try {
    localStorage.setItem(SELECTED_SENIOR_KEY, id);
  } catch {
    // ignore, the first senior is selected after a refresh
  }
};

const clearSelectedId = (): void => {
  try {
    localStorage.removeItem(SELECTED_SENIOR_KEY);
  } catch {
    // ignore, a stale id matches no senior after a refresh
  }
};

// Mounted inside ProtectedRoute, so the list is fetched for the signed-in caregiver
// and dropped on logout
export const SeniorsProvider = ({ children }: { children: ReactNode }) => {
  const [seniors, setSeniors] = useState<Senior[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [loadAttempt, setLoadAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    listSeniors()
      .then((loaded) => {
        if (cancelled) return;
        setSeniors(loaded);
        const storedId = readSelectedId();
        const restored = loaded.find((senior) => senior.id === storedId) ?? loaded[0];
        setSelectedId((current) => current ?? restored?.id ?? null);
      })
      .catch(() => {
        if (!cancelled) setLoadFailed(true);
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [loadAttempt]);

  const reloadSeniors = useCallback(() => {
    setLoadFailed(false);
    setIsLoading(true);
    setLoadAttempt((attempt) => attempt + 1);
  }, []);

  useEffect(() => {
    if (!loadFailed) return;
    window.addEventListener('online', reloadSeniors);
    return () => window.removeEventListener('online', reloadSeniors);
  }, [loadFailed, reloadSeniors]);

  const selectSenior = useCallback((id: string) => {
    setSelectedId(id);
    storeSelectedId(id);
  }, []);

  const addSenior = useCallback(async (data: SeniorFormData) => {
    const newSenior = await createSenior(data);
    setSeniors((current) => [...current, newSenior]);
    selectSenior(newSenior.id);
    return newSenior;
  }, [selectSenior]);

  const replaceSenior = useCallback(
    (updated: Senior) => setSeniors((current) => current.map((senior) => (senior.id === updated.id ? updated : senior))),
    [],
  );

  const changeSeniorPhoto = useCallback(
    async (id: string, photo: PhotoChange) => {
      if (photo.type === 'keep') return;
      try {
        if (photo.type === 'set') {
          replaceSenior(toSenior(await uploadPhoto<SeniorResponse>('seniors', id, photo.file)));
        } else {
          await deletePhoto('seniors', id);
          setSeniors((current) =>
            current.map((senior) => (senior.id === id ? { ...senior, photo_updated_at: null } : senior)),
          );
        }
      } catch (err) {
        throw new PhotoSaveError(err);
      }
    },
    [replaceSenior],
  );

  const updateSenior = useCallback(
    async (id: string, data: SeniorFormData, photo: PhotoChange) => {
      replaceSenior(await updateSeniorRequest(id, data));
      await changeSeniorPhoto(id, photo);
    },
    [replaceSenior, changeSeniorPhoto],
  );

  // May open a Google sign-in popup first (a password account passes its password instead),
  // the backend requires a recent sign-in.
  // A senior already deleted elsewhere (404) is removed from the list as well
  const deleteSenior = useCallback(
    async (id: string, password?: string) => {
      await ensureRecentSignIn(password);
      try {
        await deleteSeniorRequest(id);
      } catch (err) {
        if (!(err instanceof ApiError && err.status === 404)) throw err;
      }

      setSeniors((current) => current.filter((senior) => senior.id !== id));
      if (id !== selectedId) return;
      const nextId = nextSeniorId(seniors, id);
      if (nextId) {
        selectSenior(nextId);
      } else {
        setSelectedId(null);
        clearSelectedId();
      }
    },
    [seniors, selectedId, selectSenior],
  );

  const selectedSenior = seniors.find((senior) => senior.id === selectedId) ?? null;

  const value = useMemo(
    () => ({
      seniors,
      selectedSenior,
      isLoading,
      loadFailed,
      reloadSeniors,
      selectSenior,
      addSenior,
      updateSenior,
      changeSeniorPhoto,
      deleteSenior,
    }),
    [
      seniors,
      selectedSenior,
      isLoading,
      loadFailed,
      reloadSeniors,
      selectSenior,
      addSenior,
      updateSenior,
      changeSeniorPhoto,
      deleteSenior,
    ],
  );

  return <SeniorsContext.Provider value={value}>{children}</SeniorsContext.Provider>;
};
