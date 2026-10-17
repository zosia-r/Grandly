import { apiFetch } from "./client";

export interface Caregiver {
  id: string;
  first_name: string;
  last_name: string;
  email: string;
}

// Creates the caregiver of the signed-in user on the first login and returns the existing one afterwards
export const registerCaregiver = (): Promise<Caregiver> =>
  apiFetch<Caregiver>("/api/v1/caregivers/", { method: "POST" });
