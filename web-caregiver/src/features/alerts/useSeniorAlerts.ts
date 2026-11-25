import { useCallback, useMemo } from 'react';
import { useInfiniteQuery, useQueryClient, type InfiniteData } from '@tanstack/react-query';
import { getSeniorAlerts } from '../../api/alerts';
import { describeApiError } from '../../api/errors';
import { useTranslation } from 'react-i18next';
import { POLL_INTERVAL_MS, queryKeys } from '../../api/query-client';
import { useSeniors } from '../seniors/seniors-context';
import { toAlertItem, type AlertItem } from './alerts-data';

// Alerts loaded per page, newest first; the next page is fetched on "Show more"
export const ALERTS_PAGE_SIZE = 30;

export interface AlertsPage {
  items: AlertItem[];
  page: number;
  totalPages: number;
  // Unread alerts of the senior in total, not only on this page
  unreadCount: number;
}

export type AlertsData = InfiniteData<AlertsPage, number>;

// The alerts of the selected senior, cached per senior and polled while the tab is visible
export const useSeniorAlerts = () => {
  const { selectedSenior } = useSeniors();
  const seniorId = selectedSenior?.id ?? null;
  const queryClient = useQueryClient();

  const query = useInfiniteQuery({
    queryKey: queryKeys.alerts(seniorId ?? ''),
    queryFn: async ({ pageParam }): Promise<AlertsPage> => {
      const page = await getSeniorAlerts(seniorId!, pageParam, ALERTS_PAGE_SIZE);
      return {
        items: page.items.map(toAlertItem),
        page: page.page,
        totalPages: page.total_pages,
        unreadCount: page.unread_count,
      };
    },
    initialPageParam: 1,
    getNextPageParam: (last) => (last.page < last.totalPages ? last.page + 1 : undefined),
    enabled: Boolean(seniorId),
    refetchInterval: POLL_INTERVAL_MS,
  });

  const { refetch, fetchNextPage } = query;
  const reload = useCallback(() => void refetch(), [refetch]);
  const loadMore = useCallback(() => void fetchNextPage(), [fetchNextPage]);

  // Changes the cached pages of a senior locally (a pushed alert, an optimistic read)
  const update = useCallback(
    (id: string, change: (data: AlertsData) => AlertsData) =>
      queryClient.setQueryData<AlertsData>(queryKeys.alerts(id), (previous) => (previous ? change(previous) : previous)),
    [queryClient]
  );

  const { data, error, isPending, hasNextPage, isFetchingNextPage } = query;
  const { t } = useTranslation('errors');
  return useMemo(() => {
    // A page fetched after new alerts arrived can repeat an alert from the page before it
    const seen = new Set<string>();
    const alerts = (data?.pages ?? []).flatMap((p) => p.items).filter((a) => !seen.has(a.id) && seen.add(a.id));
    return {
      alerts,
      unreadCount: data?.pages[0]?.unreadCount ?? 0,
      loading: Boolean(seniorId) && isPending,
      // A failed refresh keeps the list that is already shown
      error: error && !data ? describeApiError(error, t('load.alerts')) : null,
      hasMore: hasNextPage,
      loadingMore: isFetchingNextPage,
      loadMore,
      reload,
      update,
    };
  }, [data, error, isPending, seniorId, hasNextPage, isFetchingNextPage, loadMore, reload, update, t]);
};
