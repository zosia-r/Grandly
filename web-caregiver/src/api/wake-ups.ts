import { apiFetch } from "./client";

// The senior's morning check-in from the greeting screen, at most one per day
export interface WakeUp {
  id: string;
  senior_id: string;
  local_date: string; // 'YYYY-MM-DD' in the senior's time zone
  woke_up_at: string; // ISO date-time, UTC
}

// Check-ins on days in [from, to] (both inclusive, 'YYYY-MM-DD' in the senior's zone), oldest first
export const getSeniorWakeUps = (seniorId: string, from: string, to: string): Promise<WakeUp[]> => {
  const query = new URLSearchParams({ from, to });
  return apiFetch<WakeUp[]>(`/api/v1/seniors/${encodeURIComponent(seniorId)}/wake-ups?${query}`);
};
