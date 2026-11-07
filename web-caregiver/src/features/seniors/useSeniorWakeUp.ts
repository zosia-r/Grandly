import { useCallback, useEffect, useMemo, useState } from "react";
import { getSeniorWakeUps, type WakeUp } from "../../api/wakeUps";
import { describeApiError } from "../../api/errors";
import { useSeniors } from "./seniors-context";

const LOAD_ERROR = "Nie udało się pobrać porannego przywitania. Spróbuj ponownie.";

// The selected senior's morning check-in on one day (date key in the senior's zone).
// Not fetched when the senior has no wake-up alert set
export const useSeniorWakeUp = (dayKey: string) => {
  const { selectedSenior: senior } = useSeniors();
  const seniorId = senior?.id ?? null;
  const enabled = Boolean(senior?.wake_up_alert_time);

  const [reloadCount, setReloadCount] = useState(0);
  const requestKey = seniorId && enabled && dayKey ? `${seniorId}|${dayKey}|${reloadCount}` : null;

  const [result, setResult] = useState<{ key: string; wakeUp: WakeUp | null; error: string | null } | null>(null);

  useEffect(() => {
    if (!seniorId || !requestKey) return;
    let cancelled = false;

    getSeniorWakeUps(seniorId, dayKey, dayKey)
      .then((wakeUps) => {
        if (!cancelled) setResult({ key: requestKey, wakeUp: wakeUps[0] ?? null, error: null });
      })
      .catch((err) => {
        if (cancelled) return;
        console.error("Failed to load wake-ups:", err);
        setResult({ key: requestKey, wakeUp: null, error: describeApiError(err, LOAD_ERROR) });
      });

    return () => {
      cancelled = true;
    };
  }, [seniorId, dayKey, requestKey]);

  const reload = useCallback(() => setReloadCount((count) => count + 1), []);

  const current = result && result.key === requestKey ? result : null;

  return useMemo(
    () => ({
      wakeUp: current?.wakeUp ?? null,
      loading: Boolean(requestKey) && !current,
      error: current?.error ?? null,
      reload,
    }),
    [current, requestKey, reload]
  );
};
