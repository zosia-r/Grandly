import { ApiError } from "./client";

// A short message for a failed request; the fallback is used for anything unexpected
export const describeApiError = (err: unknown, fallback: string): string => {
  if (err instanceof ApiError && err.status === 422) return "Serwer odrzucił wprowadzone dane. Sprawdź formularz.";
  if (err instanceof ApiError) return fallback;
  // fetch rejects with a TypeError when the backend cannot be reached at all
  if (err instanceof TypeError) return "Nie udało się połączyć z serwerem. Spróbuj ponownie później.";
  return fallback;
};
