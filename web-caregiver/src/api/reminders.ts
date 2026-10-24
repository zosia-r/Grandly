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

// Events and reminders are both reminders in the backend; the category tells them apart
export const createReminder = (data: ReminderCreate): Promise<Reminder> =>
  apiFetch<Reminder>("/api/v1/reminders/", { method: "POST", body: JSON.stringify(data) });
