import { useCallback, useMemo } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { getSeniorAlerts } from '../../api/alerts';
import { describeApiError } from '../../api/errors';
import { useTranslation } from 'react-i18next';
import { POLL_INTERVAL_MS, queryKeys } from '../../api/query-client';
import { useSeniors } from '../seniors/seniors-context';
import { toAlertItem, type AlertItem } from './alerts-data';


// The newest alerts of the selected senior, cached per senior and polled while the tab is visible
export const useSeniorAlerts = () => {
  const { selectedSenior } = useSeniors();
  const seniorId = selectedSenior?.id ?? null;
  const queryClient = useQueryClient();

  const query = useQuery({
    queryKey: queryKeys.alerts(seniorId ?? ''),
    queryFn: async () => (await getSeniorAlerts(seniorId!)).items.map(toAlertItem),
    enabled: Boolean(seniorId),
    refetchInterval: POLL_INTERVAL_MS,
  });

  const { refetch } = query;
  const reload = useCallback(() => void refetch(), [refetch]);

  // Changes the cached list of a senior locally (a pushed alert, an optimistic read)
  const update = useCallback(
    (id: string, change: (alerts: AlertItem[]) => AlertItem[]) =>
      queryClient.setQueryData<AlertItem[]>(queryKeys.alerts(id), (previous) => (previous ? change(previous) : previous)),
    [queryClient]
  );

  const { data, error, isPending } = query;
  const { t } = useTranslation('errors');
  return useMemo(
    () => ({
      alerts: data ?? [],
      loading: Boolean(seniorId) && isPending,
      // A failed refresh keeps the list that is already shown
      error: error && !data ? describeApiError(error, t('load.alerts')) : null,
      reload,
      update,
    }),
    [data, error, isPending, seniorId, reload, update, t]
  );
};
