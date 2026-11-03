import { apiFetch } from "./client";
import type { OccurrenceStatus } from "./reminders";

export type AlertType = "MISSED_TASK" | "LATE_COMPLETION" | "NO_WAKE_UP" | "SOS";

export interface AlertSenior {
  id: string;
  first_name: string;
  last_name: string;
}

// The reminder instance a MISSED_TASK or LATE_COMPLETION alert is about
export interface AlertOccurrence {
  id: string;
  reminder_id: string;
  title: string;
  scheduled_at: string; // ISO date-time, UTC
  status: OccurrenceStatus;
  completed_at: string | null;
}

export interface AlertResponse {
  id: string;
  type: AlertType;
  created_at: string; // ISO date-time, UTC
  read_at: string | null; // null = not read yet
  senior: AlertSenior;
  occurrence: AlertOccurrence | null; // null for NO_WAKE_UP and SOS
}

export interface AlertPage {
  items: AlertResponse[];
  total: number;
  page: number;
  limit: number;
  total_pages: number;
  unread_count: number;
}

export const getSeniorAlerts = (seniorId: string, limit = 100): Promise<AlertPage> => {
  const query = new URLSearchParams({ senior_id: seniorId, limit: String(limit) });
  return apiFetch<AlertPage>(`/api/v1/alerts/?${query}`);
};

export const markAlertRead = (alertId: string): Promise<AlertResponse> =>
  apiFetch<AlertResponse>(`/api/v1/alerts/${encodeURIComponent(alertId)}/read`, { method: "POST" });

export const markAllAlertsRead = (seniorId: string): Promise<void> => {
  const query = new URLSearchParams({ senior_id: seniorId });
  return apiFetch<void>(`/api/v1/alerts/read-all?${query}`, { method: "POST" });
};
