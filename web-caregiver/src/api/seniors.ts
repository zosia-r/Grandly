import { apiFetch } from "./client";
import type { Senior, SeniorFormData, SeniorSex } from "../features/seniors/seniors-data";

export interface SeniorResponse {
  id: string;
  first_name: string;
  last_name: string;
  sex: SeniorSex;
  caregiver_id: string;
  timezone: string;
  wake_up_alert_time: string | null; // "HH:MM:SS"
  paired_at: string | null; // ISO date-time, UTC; when a phone last claimed a pairing code
  photo_updated_at: string | null;
}

interface SeniorPage {
  items: SeniorResponse[];
  total: number;
  page: number;
  limit: number;
  total_pages: number;
}

export interface PairingCode {
  code: string;
  expires_at: string; // ISO date-time, UTC
}

// The backend's maximum page size
const PAGE_LIMIT = 100;

export const toSenior = (senior: SeniorResponse): Senior => ({
  id: senior.id,
  first_name: senior.first_name,
  last_name: senior.last_name,
  sex: senior.sex,
  timezone: senior.timezone,
  wake_up_alert_time: senior.wake_up_alert_time?.slice(0, 5) ?? null,
  photo_updated_at: senior.photo_updated_at,
});

// All seniors of the signed-in caregiver (the backend takes the caregiver from the token)
export const listSeniors = async (): Promise<Senior[]> => {
  const seniors: Senior[] = [];

  for (let page = 1; ; page += 1) {
    const result = await apiFetch<SeniorPage>(`/api/v1/seniors/?page=${page}&limit=${PAGE_LIMIT}`);
    seniors.push(...result.items.map(toSenior));
    if (page >= result.total_pages) return seniors;
  }
};

// Adds a senior to the signed-in caregiver; the timezone is left to the backend default
export const createSenior = async (data: SeniorFormData): Promise<Senior> =>
  toSenior(
    await apiFetch<SeniorResponse>("/api/v1/seniors/", {
      method: "POST",
      body: JSON.stringify(data),
    }),
  );

// Only the signed-in caregiver's own senior can be edited
export const updateSenior = async (seniorId: string, data: SeniorFormData): Promise<Senior> =>
  toSenior(
    await apiFetch<SeniorResponse>(`/api/v1/seniors/${encodeURIComponent(seniorId)}`, {
      method: "PATCH",
      body: JSON.stringify(data),
    }),
  );

// Deletes the senior with all their data and signs out their phone.
// The backend requires a recent sign-in, see ensureRecentSignIn
export const deleteSenior = (seniorId: string): Promise<void> =>
  apiFetch<void>(`/api/v1/seniors/${encodeURIComponent(seniorId)}`, { method: "DELETE" });

// One-time code that signs in the senior's phone; a new code replaces the previous one
export const createPairingCode = (seniorId: string): Promise<PairingCode> =>
  apiFetch<PairingCode>(`/api/v1/seniors/${encodeURIComponent(seniorId)}/pairing-code`, { method: "POST" });

// When the senior's phone was last paired, null if never
export const getSeniorPairedAt = async (seniorId: string): Promise<string | null> =>
  (await apiFetch<SeniorResponse>(`/api/v1/seniors/${encodeURIComponent(seniorId)}`)).paired_at;
