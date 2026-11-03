import { useCallback, useEffect, useMemo, useState } from 'react';
import { getSeniorAlerts } from '../../api/alerts';
import { describeApiError } from '../../api/errors';
import { useSeniors } from '../seniors/seniors-context';
import { toAlertItem, type AlertItem } from './alerts-data';

const LOAD_ERROR = 'Nie udało się pobrać powiadomień. Spróbuj ponownie.';
// Fetched again in the background, also for browsers where push notifications are off
const REFRESH_INTERVAL_MS = 60_000;

// The newest alerts of the selected senior. A refresh keeps the shown list until it arrives
export const useSeniorAlerts = () => {
  const { selectedSenior } = useSeniors();
  const seniorId = selectedSenior?.id ?? null;

  const [reloadCount, setReloadCount] = useState(0);
  // Bumped by the background refresh; not part of requestKey, so the list is not shown as loading
  const [refreshCount, setRefreshCount] = useState(0);
  const requestKey = seniorId ? `${seniorId}|${reloadCount}` : null;

  const [result, setResult] = useState<{ key: string; alerts: AlertItem[]; error: string | null } | null>(null);

  useEffect(() => {
    if (!seniorId || !requestKey) return;
    let cancelled = false;

    getSeniorAlerts(seniorId)
      .then((page) => {
        if (!cancelled) setResult({ key: requestKey, alerts: page.items.map(toAlertItem), error: null });
      })
      .catch((err) => {
        if (cancelled) return;
        console.error('Failed to load alerts:', err);
        // A failed background refresh keeps the list it already shows
        setResult((previous) =>
          previous?.key === requestKey && !previous.error
            ? previous
            : { key: requestKey, alerts: [], error: describeApiError(err, LOAD_ERROR) }
        );
      });

    return () => {
      cancelled = true;
    };
  }, [seniorId, requestKey, refreshCount]);

  useEffect(() => {
    if (!seniorId) return;
    const refresh = () => {
      if (document.visibilityState === 'visible') setRefreshCount((count) => count + 1);
    };

    const interval = window.setInterval(refresh, REFRESH_INTERVAL_MS);
    document.addEventListener('visibilitychange', refresh);
    window.addEventListener('online', refresh);
    return () => {
      window.clearInterval(interval);
      document.removeEventListener('visibilitychange', refresh);
      window.removeEventListener('online', refresh);
    };
  }, [seniorId]);

  const reload = useCallback(() => setReloadCount((count) => count + 1), []);

  // Changes the loaded list of this senior locally (a pushed alert, an optimistic read)
  const update = useCallback(
    (id: string, change: (alerts: AlertItem[]) => AlertItem[]) =>
      setResult((previous) =>
        previous && !previous.error && previous.key.startsWith(`${id}|`)
          ? { ...previous, alerts: change(previous.alerts) }
          : previous
      ),
    []
  );

  const current = result && result.key === requestKey ? result : null;

  return useMemo(
    () => ({
      alerts: current?.alerts ?? [],
      loading: Boolean(seniorId) && !current,
      error: current?.error ?? null,
      reload,
      update,
    }),
    [current, seniorId, reload, update]
  );
};
