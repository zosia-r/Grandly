import { apiFetch } from "./client";

export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
  caregiver_id: string;
  // IANA name, e.g. "Europe/Warsaw". Reminder times are local to this zone
  timezone: string;
  wake_up_alert_time: string | null;
}

export interface SeniorPage {
  items: Senior[];
  total: number;
  page: number;
  limit: number;
  total_pages: number;
}

// Seniors of the signed-in caregiver (the backend returns only the caregiver's own seniors when filtered)
export const listSeniors = (caregiverId: string): Promise<SeniorPage> =>
  apiFetch<SeniorPage>(`/api/v1/seniors/?caregiver_id=${encodeURIComponent(caregiverId)}&limit=100`);
