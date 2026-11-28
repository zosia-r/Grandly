import { useCallback, useMemo } from "react";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { getSeniorVoiceReport } from "../../api/voice";
import { describeApiError } from "../../api/errors";
import { POLL_INTERVAL_MS, queryKeys } from "../../api/query-client";
import { useSeniors } from "../seniors/seniors-context";
import { todayKeyInZone } from "../seniors/senior-time";
import { type ReportPeriod, isPending, periodStartKey } from "./ml-reports-data";
import { USE_VOICE_REPORT_MOCK, getMockVoiceReport } from "./voice-report-mock";

// The selected senior's voice report for the period, counted back from today in the senior's zone.
// Polled while a session is still being processed
export const useVoiceReport = (period: ReportPeriod) => {
  const { selectedSenior: senior } = useSeniors();
  const seniorId = senior?.id ?? null;
  const from = senior ? periodStartKey(todayKeyInZone(senior.timezone), period) : "";

  const query = useQuery({
    queryKey: queryKeys.voiceReport(seniorId ?? "", from),
    queryFn: () => (USE_VOICE_REPORT_MOCK ? getMockVoiceReport(from) : getSeniorVoiceReport(seniorId!, from)),
    enabled: Boolean(seniorId),
    refetchInterval: (q) => (q.state.data?.sessions.some(isPending) ? POLL_INTERVAL_MS : false),
  });

  const { refetch } = query;
  const reload = useCallback(() => void refetch(), [refetch]);

  const { data, error, isPending: loading } = query;
  const { t } = useTranslation("errors");
  return useMemo(
    () => ({
      report: data ?? null,
      loading: Boolean(seniorId) && loading,
      error: error && data === undefined ? describeApiError(error, t("load.voiceReport")) : null,
      reload,
    }),
    [data, error, loading, seniorId, reload, t]
  );
};

