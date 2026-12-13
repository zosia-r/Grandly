import { apiFetch } from "./client";

export interface Caregiver {
  id: string;
  first_name: string;
  last_name: string;
  email: string;
  phone_number: string | null;
  photo_updated_at: string | null;
}

// Mirrors CaregiverUpdate on the backend; the email comes from Google and cannot be edited
export interface CaregiverFormData {
  first_name: string;
  last_name: string;
  phone_number: string | null;
}

// Registers the signed-in user as a caregiver on the first login (idempotent afterwards)
export const registerCaregiver = (): Promise<Caregiver> =>
  apiFetch<Caregiver>("/api/v1/caregivers/", { method: "POST" });

// Only the signed-in caregiver's own record can be read
export const getCaregiver = (id: string): Promise<Caregiver> =>
  apiFetch<Caregiver>(`/api/v1/caregivers/${encodeURIComponent(id)}`);

// Only the signed-in caregiver's own record can be edited
export const updateCaregiver = (id: string, data: CaregiverFormData): Promise<Caregiver> =>
  apiFetch<Caregiver>(`/api/v1/caregivers/${encodeURIComponent(id)}`, {
    method: "PATCH",
    body: JSON.stringify(data),
  });

// Deletes the caregiver with all their seniors and data, and the Firebase account.
// The backend requires a recent sign-in, see ensureRecentSignIn
export const deleteCaregiver = (id: string): Promise<void> =>
  apiFetch<void>(`/api/v1/caregivers/${encodeURIComponent(id)}`, { method: "DELETE" });
