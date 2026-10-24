import { apiFetch } from "./client";

// Stable keys of the categories seeded by the backend (backend/app/db/seed_data.py)
export type CategoryCode = "MEDICATION" | "MEASUREMENT" | "DOCTOR" | "BIRTHDAY" | "EVENT" | "OTHER";

// Fixed reminder categories seeded by the backend
export interface Category {
  id: string;
  code: CategoryCode;
  requires_confirmation: boolean;
  grace_minutes: number | null;
  notify_caregiver_on_miss: boolean;
  all_day: boolean;
  show_in_calendar: boolean;
  notify_minutes_before: number[];
}

export const listCategories = (): Promise<Category[]> => apiFetch<Category[]>("/api/v1/categories/");
