import { apiFetch } from "./client";
import type { Category } from "./categories";

export type OccurrenceStatus = "PENDING" | "DONE" | "MISSED" | "SKIPPED" | "CANCELLED";

// One instance of a reminder in time. `id` is null while the occurrence is only calculated from the rule
export interface Occurrence {
  id: string | null;
  reminder_id: string;
  original_scheduled_at: string;
  scheduled_at: string;
  status: OccurrenceStatus;
  completed_at: string | null;
  title: string;
  description: string | null;
  category: Category;
}

// `from` is inclusive and `to` exclusive; both are ISO datetimes with a timezone
export const getSeniorOccurrences = (seniorId: string, from: string, to: string): Promise<Occurrence[]> => {
  const query = new URLSearchParams({ from, to });
  return apiFetch<Occurrence[]>(`/api/v1/seniors/${encodeURIComponent(seniorId)}/occurrences?${query}`);
};

export interface OccurrenceUpdate {
  original_scheduled_at: string;
  status?: Exclude<OccurrenceStatus, "MISSED">;
  scheduled_at?: string;
  completed_at?: string | null;
}

export const updateOccurrence = (reminderId: string, data: OccurrenceUpdate): Promise<Occurrence> =>
  apiFetch<Occurrence>(`/api/v1/reminders/${encodeURIComponent(reminderId)}/occurrences`, {
    method: "PATCH",
    body: JSON.stringify(data),
  });

export interface ReminderCreate {
  senior_id: string;
  category_id: string;
  title: string;
  description: string | null;
  // The senior's local wall-clock time without a timezone, e.g. "2026-10-24T08:00:00"
  starts_at_local: string;
  // null = one-time reminder
  rrule: string | null;
}

export interface Reminder extends ReminderCreate {
  id: string;
  is_active: boolean;
  created_at: string;
  updated_at: string;
}

export const createReminder = (data: ReminderCreate): Promise<Reminder> =>
  apiFetch<Reminder>("/api/v1/reminders/", { method: "POST", body: JSON.stringify(data) });

export type ReminderUpdate = Partial<Omit<ReminderCreate, "senior_id">>;

export const getReminder = (reminderId: string): Promise<Reminder> =>
  apiFetch<Reminder>(`/api/v1/reminders/${encodeURIComponent(reminderId)}`);

export const updateReminder = (reminderId: string, data: ReminderUpdate): Promise<Reminder> =>
  apiFetch<Reminder>(`/api/v1/reminders/${encodeURIComponent(reminderId)}`, {
    method: "PATCH",
    body: JSON.stringify(data),
  });

export const deleteReminder = (reminderId: string): Promise<void> =>
  apiFetch<void>(`/api/v1/reminders/${encodeURIComponent(reminderId)}`, { method: "DELETE" });
