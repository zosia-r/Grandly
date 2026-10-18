import { createContext, useContext } from "react";
import type { Senior } from "../../api/seniors";

export interface SeniorContextValue {
  // The caregiver's senior whose calendar and reminders are shown; null when there is none (or not loaded yet)
  senior: Senior | null;
  loading: boolean;
  error: string | null;
  retry: () => void;
}

export const SeniorContext = createContext<SeniorContextValue | null>(null);

export const useSenior = () => {
  const ctx = useContext(SeniorContext);
  if (!ctx) throw new Error("useSenior must be used within SeniorProvider");
  return ctx;
};
