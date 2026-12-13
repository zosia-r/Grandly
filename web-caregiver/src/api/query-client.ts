import { QueryClient } from '@tanstack/react-query';
import { ApiError } from './client';

// Data younger than this is served from the cache, also when coming back to the browser tab
export const DEFAULT_STALE_TIME_MS = 30_000;
// Lists that change on the backend by themselves (alerts, occurrence statuses) are polled while the tab is visible
export const POLL_INTERVAL_MS = 60_000;

// A 4xx answer will not change on a retry; network errors and 5xx get one more try
const shouldRetry = (failureCount: number, error: unknown) =>
  !(error instanceof ApiError && error.status < 500) && failureCount < 1;

export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: DEFAULT_STALE_TIME_MS,
      gcTime: 10 * 60_000,
      retry: shouldRetry,
      refetchOnWindowFocus: true,
      refetchOnReconnect: true,
      refetchIntervalInBackground: false,
    },
  },
});

// Query keys in one place, so a change can invalidate everything that depends on it
export const queryKeys = {
  alerts: (seniorId: string) => ['alerts', seniorId] as const,
  occurrences: (seniorId: string) => ['occurrences', seniorId] as const,
  occurrenceRange: (seniorId: string, fromIso: string, toIso: string) => ['occurrences', seniorId, fromIso, toIso] as const,
  wakeUps: (seniorId: string, dayKey: string) => ['wakeUps', seniorId, dayKey] as const,
  voiceReport: (seniorId: string, from: string) => ['voiceReport', seniorId, from] as const,
  categories: ['categories'] as const,
  photo: (owner: string, id: string, version: string) => ['photo', owner, id, version] as const,
};

// Frees a photo's object URL together with its cache entry (also on logout)
queryClient.getQueryCache().subscribe((event) => {
  if (event.type !== 'removed' || event.query.queryKey[0] !== 'photo') return;
  const url: unknown = event.query.state.data;
  if (typeof url === 'string') URL.revokeObjectURL(url);
});
