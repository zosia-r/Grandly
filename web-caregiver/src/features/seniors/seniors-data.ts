
export interface Senior {
  id: string;
  first_name: string;
  last_name: string;
  // IANA name, e.g. "Europe/Warsaw"; reminder times are local to this zone
  timezone: string;
  wake_up_alert_time: string | null; // "HH:MM", local time of the senior
  // Mock: the backend has no photos yet, set only through a local edit (data URL)
  photo_url?: string | null;
}

// Mirrors SeniorCreate on the backend (caregiver_id and timezone are filled in there)
export interface SeniorFormData {
  first_name: string;
  last_name: string;
  wake_up_alert_time: string | null;
}

export const SENIOR_NAME_MAX_LENGTH = 100;
export const SENIOR_PHOTO_MAX_BYTES = 2 * 1024 * 1024;

export type SeniorFieldErrors = Partial<Record<'first_name' | 'last_name', string>>;

// Names only, so the caregiver's account form reuses it
export const validateSeniorForm = (data: Pick<SeniorFormData, 'first_name' | 'last_name'>): SeniorFieldErrors => {
  const errors: SeniorFieldErrors = {};
  if (!data.first_name) errors.first_name = 'Podaj imię.';
  if (!data.last_name) errors.last_name = 'Podaj nazwisko.';
  return errors;
};

// Rejects with a message to show under the photo picker
export const readPhotoAsDataUrl = (file: File): Promise<string> =>
  new Promise((resolve, reject) => {
    if (!file.type.startsWith('image/')) return reject(new Error('Wybierz plik graficzny.'));
    if (file.size > SENIOR_PHOTO_MAX_BYTES) return reject(new Error('Zdjęcie może mieć najwyżej 2 MB.'));
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as string);
    reader.onerror = () => reject(new Error('Nie udało się wczytać zdjęcia.'));
    reader.readAsDataURL(file);
  });

export const getSeniorFullName = (senior: Senior): string =>
  `${senior.first_name} ${senior.last_name}`;
