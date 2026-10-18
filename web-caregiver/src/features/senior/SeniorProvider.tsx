import { useEffect, useMemo, useState, type ReactNode } from "react";
import { describeApiError } from "../../api/errors";
import { listSeniors, type Senior } from "../../api/seniors";
import { useAuth } from "../../auth/AuthContext";
import { SeniorContext } from "./senior-context";

const LOAD_ERROR = "Nie udało się pobrać danych podopiecznego. Spróbuj ponownie.";

// Loads the caregiver's senior once the caregiver is signed in
export const SeniorProvider = ({ children }: { children: ReactNode }) => {
  const { caregiver } = useAuth();
  const caregiverId = caregiver?.id ?? null;

  const [retryCount, setRetryCount] = useState(0);
  // Result is tagged with the request it came from, so a stale response never shows up as the current one
  const requestKey = caregiverId ? `${caregiverId}|${retryCount}` : null;
  const [result, setResult] = useState<{
    key: string;
    senior: Senior | null;
    error: string | null;
  } | null>(null);

  useEffect(() => {
    if (!caregiverId || !requestKey) return;
    let cancelled = false;

    listSeniors(caregiverId)
      .then((page) => {
        if (cancelled) return;
        // The app works with one senior at a time; the first one is taken for now
        setResult({ key: requestKey, senior: page.items[0] ?? null, error: null });
      })
      .catch((err) => {
        if (cancelled) return;
        console.error("Failed to load senior data:", err);
        setResult({ key: requestKey, senior: null, error: describeApiError(err, LOAD_ERROR) });
      });

    return () => {
      cancelled = true;
    };
  }, [caregiverId, requestKey]);

  const current = result && result.key === requestKey ? result : null;

  const value = useMemo(
    () => ({
      senior: current?.senior ?? null,
      loading: Boolean(caregiverId) && !current,
      error: current?.error ?? null,
      retry: () => setRetryCount((count) => count + 1),
    }),
    [caregiverId, current]
  );

  return <SeniorContext.Provider value={value}>{children}</SeniorContext.Provider>;
};
