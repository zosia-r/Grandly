import { useCallback, useEffect, useMemo, useState } from "react";
import { getSeniorOccurrences, type Occurrence } from "../../api/reminders";
import { describeApiError } from "../../api/errors";
import { useSeniors } from "./seniors-context";
import { addDaysToKey, zonedDateTimeToIso } from "./senior-time";

const LOAD_ERROR = "Nie udało się pobrać przypomnień. Spróbuj ponownie.";

// Occurrences of the selected senior between two calendar days in the senior's time zone (both inclusive)
export const useSeniorOccurrences = (fromKey: string, toKey: string) => {
  const { selectedSenior: senior } = useSeniors();
  const timeZone = senior?.timezone ?? null;
  const seniorId = senior?.id ?? null;

  const [reloadCount, setReloadCount] = useState(0);
  const fromIso = timeZone ? zonedDateTimeToIso(fromKey, "00:00", timeZone) : null;
  const toIso = timeZone ? zonedDateTimeToIso(addDaysToKey(toKey, 1), "00:00", timeZone) : null;
  const requestKey = seniorId && fromIso && toIso ? `${seniorId}|${fromIso}|${toIso}|${reloadCount}` : null;

  const [result, setResult] = useState<{ key: string; occurrences: Occurrence[]; error: string | null } | null>(null);

  useEffect(() => {
    if (!seniorId || !fromIso || !toIso || !requestKey) return;
    let cancelled = false;

    getSeniorOccurrences(seniorId, fromIso, toIso)
      .then((occurrences) => {
        if (!cancelled) setResult({ key: requestKey, occurrences, error: null });
      })
      .catch((err) => {
        if (cancelled) return;
        console.error("Failed to load occurrences:", err);
        setResult({ key: requestKey, occurrences: [], error: describeApiError(err, LOAD_ERROR) });
      });

    return () => {
      cancelled = true;
    };
  }, [seniorId, fromIso, toIso, requestKey]);

  const reload = useCallback(() => setReloadCount((count) => count + 1), []);

  const current = result && result.key === requestKey ? result : null;

  return useMemo(
    () => ({
      occurrences: result?.occurrences ?? [],
      loading: Boolean(seniorId) && !current,
      error: current?.error ?? null,
      reload,
    }),
    [result, current, seniorId, reload]
  );
};
