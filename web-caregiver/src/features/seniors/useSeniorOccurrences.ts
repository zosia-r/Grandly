import { useCallback, useMemo } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { getSeniorOccurrences } from "../../api/reminders";
import { describeApiError } from "../../api/errors";
import { useTranslation } from "react-i18next";
import { POLL_INTERVAL_MS, queryKeys } from "../../api/query-client";
import { useSeniors } from "./seniors-context";
import { addDaysToKey, zonedDateTimeToIso } from "../../utils/time-zone";


// Occurrences of the selected senior between two date keys (both inclusive, in the senior's zone)
export const useSeniorOccurrences = (fromKey: string, toKey: string) => {
  const { selectedSenior: senior } = useSeniors();
  const timeZone = senior?.timezone ?? null;
  const seniorId = senior?.id ?? null;
  const queryClient = useQueryClient();

  const fromIso = timeZone && fromKey ? zonedDateTimeToIso(fromKey, "00:00", timeZone) : null;
  const toIso = timeZone && toKey ? zonedDateTimeToIso(addDaysToKey(toKey, 1), "00:00", timeZone) : null;
  const enabled = Boolean(seniorId && fromIso && toIso);

  const query = useQuery({
    queryKey: queryKeys.occurrenceRange(seniorId ?? "", fromIso ?? "", toIso ?? ""),
    queryFn: () => getSeniorOccurrences(seniorId!, fromIso!, toIso!),
    enabled,
    refetchInterval: POLL_INTERVAL_MS,
    // While another month loads, the previous one of the same senior stays on screen
    placeholderData: (previous, previousQuery) =>
      previousQuery?.queryKey[1] === seniorId ? previous : undefined,
  });

  // Every range of this senior (e.g. the dashboard's today and the calendar's month) is refreshed together
  const reload = useCallback(() => {
    if (seniorId) void queryClient.invalidateQueries({ queryKey: queryKeys.occurrences(seniorId) });
  }, [queryClient, seniorId]);

  const { data, error, isPending, isPlaceholderData } = query;
  const { t } = useTranslation('errors');
  return useMemo(
    () => ({
      occurrences: data ?? [],
      loading: Boolean(seniorId) && (isPending || isPlaceholderData),
      error: error && !data ? describeApiError(error, t("load.reminders")) : null,
      reload,
    }),
    [data, error, isPending, isPlaceholderData, seniorId, reload, t]
  );
};
