import { useCallback, useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { getSeniorWakeUps } from "../../api/wake-ups";
import { describeApiError } from "../../api/errors";
import { useTranslation } from "react-i18next";
import { POLL_INTERVAL_MS, queryKeys } from "../../api/query-client";
import { useSeniors } from "./seniors-context";


// The selected senior's morning check-in on one day (date key in the senior's zone).
// Not fetched when the senior has no wake-up alert set
export const useSeniorWakeUp = (dayKey: string) => {
  const { selectedSenior: senior } = useSeniors();
  const seniorId = senior?.id ?? null;
  const enabled = Boolean(seniorId && senior?.wake_up_alert_time && dayKey);

  const query = useQuery({
    queryKey: queryKeys.wakeUps(seniorId ?? "", dayKey),
    queryFn: async () => (await getSeniorWakeUps(seniorId!, dayKey, dayKey))[0] ?? null,
    enabled,
    refetchInterval: POLL_INTERVAL_MS,
  });

  const { refetch } = query;
  const reload = useCallback(() => void refetch(), [refetch]);

  const { data, error, isPending } = query;
  const { t } = useTranslation('errors');
  return useMemo(
    () => ({
      wakeUp: data ?? null,
      loading: enabled && isPending,
      error: error && data === undefined ? describeApiError(error, t("load.wakeUp")) : null,
      reload,
    }),
    [data, error, isPending, enabled, reload, t]
  );
};
