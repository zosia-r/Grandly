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
