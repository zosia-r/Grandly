import { ApiError } from "./client";
import { i18n } from "../i18n";

// A short message for a failed request; the fallback is used for anything unexpected
export const describeApiError = (err: unknown, fallback: string): string => {
  if (err instanceof ApiError && err.status === 422) return i18n.t("errors:invalidData");
  if (err instanceof ApiError) return fallback;
  // fetch rejects with a TypeError when the backend cannot be reached at all
  if (err instanceof TypeError) return i18n.t("errors:network");
  return fallback;
};
