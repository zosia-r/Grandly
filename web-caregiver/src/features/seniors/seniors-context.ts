import { createContext, useContext } from 'react';
import type { Senior, SeniorFormData } from './seniors-data';

interface SeniorsContextValue {
  seniors: Senior[];
  selectedSenior: Senior | null;
  isLoading: boolean;
  loadFailed: boolean;
  reloadSeniors: () => void;
  selectSenior: (id: string) => void;
  addSenior: (data: SeniorFormData) => Promise<Senior>;
  updateSenior: (id: string, data: SeniorFormData, photoUrl: string | null) => Promise<void>;
  deleteSenior: (id: string, password?: string) => Promise<void>;
}

export const SeniorsContext = createContext<SeniorsContextValue | null>(null);

export const useSeniors = () => {
  const ctx = useContext(SeniorsContext);
  if (!ctx) throw new Error('useSeniors must be used within SeniorsProvider');
  return ctx;
};
