import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { ApiError } from '../../api/client';
import {
  createSenior,
  deleteSenior as deleteSeniorRequest,
  listSeniors,
  updateSenior as updateSeniorRequest,
} from '../../api/seniors';
import { ensureRecentSignIn } from '../../firebase';
import { SeniorsContext } from './seniors-context';
import type { Senior, SeniorFormData } from './seniors-data';
import {
  applySeniorChanges,
  nextSeniorId,
  NO_SENIOR_CHANGES,
  type SeniorLocalChanges,
} from './senior-local-changes';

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
  const [fetchedSeniors, setFetchedSeniors] = useState<Senior[]>([]);
  const [localChanges, setLocalChanges] = useState<SeniorLocalChanges>(NO_SENIOR_CHANGES);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  const [loadAttempt, setLoadAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    listSeniors()
      .then((loaded) => {
        if (cancelled) return;
        setFetchedSeniors(loaded);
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
    setFetchedSeniors((current) => [...current, newSenior]);
    selectSenior(newSenior.id);
    return newSenior;
  }, [selectSenior]);

  const seniors = useMemo(() => applySeniorChanges(fetchedSeniors, localChanges), [fetchedSeniors, localChanges]);

  // The photo is a mock kept in the page's state only, see senior-local-changes.ts
  const updateSenior = useCallback(async (id: string, data: SeniorFormData, photoUrl: string | null) => {
    const updated = await updateSeniorRequest(id, data);
    setFetchedSeniors((current) => current.map((senior) => (senior.id === id ? updated : senior)));
    setLocalChanges((current) => ({ ...current, [id]: { photo_url: photoUrl } }));
  }, []);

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

      setFetchedSeniors((current) => current.filter((senior) => senior.id !== id));
      setLocalChanges((current) => {
        const edits = { ...current };
        delete edits[id];
        return edits;
      });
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
      deleteSenior,
    }),
    [seniors, selectedSenior, isLoading, loadFailed, reloadSeniors, selectSenior, addSenior, updateSenior, deleteSenior],
  );

  return <SeniorsContext.Provider value={value}>{children}</SeniorsContext.Provider>;
};
