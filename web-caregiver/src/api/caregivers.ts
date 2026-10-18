import { apiFetch } from "./client";

export interface Caregiver {
  id: string;
  first_name: string;
  last_name: string;
  email: string;
}

// Registers the signed-in user as a caregiver on the first login (idempotent afterwards)
export const registerCaregiver = (): Promise<Caregiver> =>
  apiFetch<Caregiver>("/api/v1/caregivers/", { method: "POST" });

// Only the signed-in caregiver's own record can be read
export const getCaregiver = (id: string): Promise<Caregiver> =>
  apiFetch<Caregiver>(`/api/v1/caregivers/${encodeURIComponent(id)}`);
