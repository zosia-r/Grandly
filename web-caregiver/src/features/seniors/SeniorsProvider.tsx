import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react';
import { createSenior, listSeniors } from '../../api/seniors';
import { SeniorsContext } from './seniors-context';
import type { Senior, SeniorFormData } from './seniors-data';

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

// Mounted inside ProtectedRoute, so the list is fetched for the signed-in caregiver
// and dropped on logout
export const SeniorsProvider = ({ children }: { children: ReactNode }) => {
  const [seniors, setSeniors] = useState<Senior[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadFailed, setLoadFailed] = useState(false);
  // Bumped to fetch the list again after a failure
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

  // A failure is usually a dropped connection, so try again as soon as it is back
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

  const selectedSenior = seniors.find((senior) => senior.id === selectedId) ?? null;

  const value = useMemo(
    () => ({ seniors, selectedSenior, isLoading, loadFailed, reloadSeniors, selectSenior, addSenior }),
    [seniors, selectedSenior, isLoading, loadFailed, reloadSeniors, selectSenior, addSenior],
  );

  return <SeniorsContext.Provider value={value}>{children}</SeniorsContext.Provider>;
};
